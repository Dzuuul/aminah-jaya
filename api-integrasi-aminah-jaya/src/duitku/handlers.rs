use std::sync::Arc;

use axum::{
    extract::{Form, Json, Query, State},
    http::StatusCode,
    response::{IntoResponse, Response},
};
use serde::Deserialize;
use tracing::{error, info, warn};

use crate::config::env::Config;
use crate::duitku::client::{DuitkuClient, DuitkuClientError};
use crate::duitku::models::{
    CreatePaymentRequest, DuitkuCallbackPayload, generate_callback_signature,
};
use crate::models::response::ApiResponse;
use crate::services::email_service;

#[derive(Deserialize)]
pub struct GetPaymentMethodsQuery {
    pub amount: i64,
}

pub async fn get_payment_methods_handler(
    State(config): State<Arc<Config>>,
    Query(query): Query<GetPaymentMethodsQuery>,
) -> impl IntoResponse {
    let client = DuitkuClient::new(config.duitku.clone());
    match client.get_payment_methods(query.amount).await {
        Ok(response) => match response.payment_fee {
            Some(fees) => (StatusCode::OK, Json(ApiResponse::success(fees))).into_response(),
            None => {
                // Duitku tidak mengembalikan payment_fee — anggap ini kegagalan upstream,
                // jangan ditampilkan seolah sukses dengan daftar kosong.
                warn!(
                    response_code = %response.response_code,
                    response_message = %response.response_message,
                    "Duitku tidak mengembalikan payment_fee"
                );
                (
                    StatusCode::BAD_GATEWAY,
                    Json(ApiResponse::<()>::error(
                        &format!("Gagal memuat metode pembayaran: {}", response.response_message),
                        None,
                    )),
                )
                    .into_response()
            }
        },
        Err(DuitkuClientError::Network(e)) => {
            error!("Koneksi ke Duitku gagal: {}", e);
            (
                StatusCode::BAD_GATEWAY,
                Json(ApiResponse::<()>::error("Gagal menghubungi payment gateway", None)),
            )
                .into_response()
        }
        Err(e) => {
            error!("Gagal mendapatkan payment methods: {:?}", e);
            (
                StatusCode::INTERNAL_SERVER_ERROR,
                Json(ApiResponse::<()>::error("Gagal memuat metode pembayaran", None)),
            )
                .into_response()
        }
    }
}

pub async fn create_payment_handler(
    State(config): State<Arc<Config>>,
    Json(body): Json<CreatePaymentRequest>,
) -> Response {
    let client = DuitkuClient::new(config.duitku.clone());

    let inquiry_request = client.build_inquiry_request(
        body.merchant_order_id,
        body.payment_amount,
        body.payment_method,
        body.product_details,
        body.email,
        body.phone_number,
        body.customer_va_name,
        body.additional_param,
        body.return_url,
        body.expiry_period,
    );

    match client.create_inquiry(&inquiry_request).await {
        Ok(response) => {
            if response.is_success() {
                info!(
                    order_id = %inquiry_request.merchant_order_id,
                    reference = ?response.reference,
                    "Duitku inquiry berhasil"
                );
                
                // Send email instruction asynchronously
                let resend_api_key = config.resend_api_key.clone();
                let to_email = inquiry_request.email.clone();
                let order_id = inquiry_request.merchant_order_id.clone();
                let response_clone = response.clone();
                tokio::spawn(async move {
                    email_service::send_payment_instruction(resend_api_key, to_email, order_id, response_clone).await;
                });

                (StatusCode::OK, Json(response)).into_response()
            } else {
                warn!(
                    order_id = %inquiry_request.merchant_order_id,
                    status_code = ?response.status_code,
                    status_message = ?response.status_message,
                    "Duitku inquiry ditolak oleh Duitku"
                );
                (
                    StatusCode::BAD_REQUEST,
                    Json(serde_json::json!({
                        "error": "Pembayaran ditolak oleh gateway",
                        "detail": response.status_message.as_deref().unwrap_or("Payment channel not available / Gateway Error")
                    })),
                ).into_response()
            }
        }
        Err(DuitkuClientError::Network(e)) => {
            error!("Koneksi ke Duitku gagal: {}", e);
            (
                StatusCode::BAD_GATEWAY,
                Json(serde_json::json!({ "error": "Gagal menghubungi payment gateway" })),
            )
                .into_response()
        }
        Err(DuitkuClientError::Http(status, body)) => {
            error!("Duitku mengembalikan HTTP {}: {}", status, body);
            (
                StatusCode::BAD_GATEWAY,
                Json(serde_json::json!({ "error": "Payment gateway error", "detail": body })),
            )
                .into_response()
        }
        Err(DuitkuClientError::Parse(e)) => {
            error!("Gagal parse respons Duitku: {}", e);
            (
                StatusCode::INTERNAL_SERVER_ERROR,
                Json(serde_json::json!({ "error": "Invalid response from payment gateway" })),
            )
                .into_response()
        }
    }
}

pub async fn duitku_callback_handler(
    State(config): State<Arc<Config>>,
    Form(payload): Form<DuitkuCallbackPayload>,
) -> Response {
    let expected_signature = generate_callback_signature(
        &payload.merchant_code,
        &payload.amount,
        &payload.merchant_order_id,
        &config.duitku.api_key,
    );

    if !crate::security::constant_time_eq(payload.signature.as_bytes(), expected_signature.as_bytes()) {
        warn!(
            order_id = %payload.merchant_order_id,
            "Signature callback Duitku tidak valid"
        );
        return StatusCode::UNAUTHORIZED.into_response();
    }

    if !payload.is_payment_success() {
        info!(
            order_id = %payload.merchant_order_id,
            result_code = %payload.result_code,
            "Callback Duitku diterima, pembayaran belum sukses"
        );
        return (StatusCode::OK, "OK").into_response();
    }

    info!(
        order_id = %payload.merchant_order_id,
        reference = ?payload.reference,
        payment_code = ?payload.payment_code,
        "Pembayaran Duitku sukses — memanggil webhook CMS"
    );

    let client = crate::http_client::shared_client();
    let webhook_payload = serde_json::json!({
        "order_number": payload.merchant_order_id,
        "amount": payload.amount,
    });

    let webhook_url = format!("{}/api/webhook/duitku", config.cms_api_url);
    let webhook_result = client
        .post(&webhook_url)
        .header("Authorization", format!("Bearer {}", config.webhook_secret))
        .json(&webhook_payload)
        .send()
        .await;

    match webhook_result {
        Ok(res) if res.status().is_success() => {
            info!(order_id = %payload.merchant_order_id, "Berhasil update status di CMS");
            (StatusCode::OK, "OK").into_response()
        }
        Ok(res) if res.status() == StatusCode::BAD_REQUEST || res.status() == StatusCode::NOT_FOUND => {
            // Penolakan permanen dari CMS (nominal tidak cocok / order tidak ditemukan / order
            // sudah bukan "unpaid"). Retry oleh Duitku tidak akan mengubah hasil ini, jadi tetap
            // ack "OK" supaya Duitku berhenti mengirim ulang — tapi order SENGAJA TIDAK
            // ditandai lunas di sisi CMS. Log keras karena ini butuh peninjauan manual.
            let body = res.text().await.unwrap_or_default();
            error!(
                order_id = %payload.merchant_order_id,
                cms_response = %body,
                "CMS menolak permanen callback Duitku — order TIDAK ditandai lunas, perlu ditinjau manual"
            );
            (StatusCode::OK, "OK").into_response()
        }
        Ok(res) => {
            // Kegagalan transient di sisi CMS (5xx dll) — jangan ack "OK" supaya Duitku retry
            // callback ini nanti, daripada order pembayaran sukses tapi status tetap "unpaid".
            warn!(order_id = %payload.merchant_order_id, status = %res.status(), "Gagal update status di CMS, minta Duitku retry");
            (StatusCode::INTERNAL_SERVER_ERROR, "FAILED").into_response()
        }
        Err(e) => {
            error!(order_id = %payload.merchant_order_id, error = %e, "Gagal memanggil webhook CMS, minta Duitku retry");
            (StatusCode::INTERNAL_SERVER_ERROR, "FAILED").into_response()
        }
    }
}
