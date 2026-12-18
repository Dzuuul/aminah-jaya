import { Show, createResource, createSignal } from "solid-js";
import { Title } from "@solidjs/meta";
import { A, useSearchParams } from "@solidjs/router";
import { formatCurrency, getOrderByNumber, isUnauthorized, type CustomerOrder } from "~/lib/api";
import { awaitsPayment, courierLabel, orderHelpUrl, paymentMethodLabel } from "~/lib/orders";
import Navbar from "~/components/Navbar";
import Footer from "~/components/Footer";
import Loading from "~/components/ui/Loading";

type OrderResult = { order?: CustomerOrder; error?: string };

export default function SuccessPage() {
  const [params] = useSearchParams<{ order_number?: string; payment_failed?: string }>();

  // Pesanan hanya bisa dibaca pemiliknya, jadi dimuat di browser (token ada di localStorage).
  const [result, { refetch }] = createResource(
    () => typeof window !== "undefined" && params.order_number,
    async (orderNumber): Promise<OrderResult> => {
      try {
        return { order: await getOrderByNumber(orderNumber) };
      } catch (e) {
        return {
          error: isUnauthorized(e)
            ? "Masuk ke akun Anda untuk melihat pesanan ini."
            : e instanceof Error
              ? e.message
              : "Pesanan belum bisa dimuat.",
        };
      }
    },
  );
  const [refreshing, setRefreshing] = createSignal(false);
  const order = () => result.latest?.order;
  const unpaid = () => !!order() && awaitsPayment(order()!);
  const cancelled = () => ["cancelled", "refunded"].includes(order()?.status || "");
  const orderHref = () => `/profile?tab=orders&order=${encodeURIComponent(params.order_number || "")}`;

  const handleRefresh = async () => {
    setRefreshing(true);
    await refetch();
    setRefreshing(false);
  };

  const heading = () =>
    cancelled() ? "Pesanan Dibatalkan" : unpaid() ? "Menunggu Pembayaran" : "Pesanan Berhasil Dibuat";

  return (
    <>
      <Title>Status Pesanan | Aminah Jaya</Title>
      <Navbar />
      <main class="cart-page">
        <div class="container">
          <div class="cart-steps">
            <div class="step">
              <span class="step-num">1</span>
              <span>Keranjang belanja</span>
            </div>
            <div class="step-line"></div>
            <div class="step">
              <span class="step-num">2</span>
              <span>Checkout</span>
            </div>
            <div class="step-line"></div>
            <div class="step active">
              <span class="step-num">3</span>
              <span>Selesai</span>
            </div>
          </div>

          <div class="success-card" classList={{ "pending-card": unpaid() }}>
            <Show when={order()} fallback={
              <Show
                when={params.order_number && !result.latest?.error}
                fallback={
                  <>
                    <h1 class="success-title">Pesanan tidak bisa ditampilkan</h1>
                    <p class="success-subtitle" role="alert">
                      {result.latest?.error || "Nomor pesanan tidak ada di alamat halaman ini."}
                    </p>
                    <div class="success-actions">
                      <A href="/profile?tab=orders" class="btn btn-primary">Lihat pesanan saya</A>
                      <A href="/" class="btn btn-outline">Beranda</A>
                    </div>
                  </>
                }
              >
                <Loading message="Memeriksa pesanan..." />
              </Show>
            }>
              <div
                class="success-icon-wrapper"
                style={unpaid() || cancelled() ? { background: "#fef3c7", color: "#b45309" } : undefined}
                aria-hidden="true"
              >
                <svg width="40" height="40" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3">
                  <Show
                    when={unpaid() || cancelled()}
                    fallback={<polyline points="20 6 9 17 4 12"></polyline>}
                  >
                    <circle cx="12" cy="12" r="10"></circle>
                    <polyline points="12 6 12 12 16 14"></polyline>
                  </Show>
                </svg>
              </div>
              <h1 class="success-title">{heading()}</h1>
              <p class="success-subtitle">
                <Show when={!cancelled()} fallback="Pesanan ini sudah dibatalkan dan tidak perlu dibayar.">
                  <Show
                    when={unpaid()}
                    fallback="Terima kasih sudah berbelanja di Aminah Jaya. Pesanan Anda kami siapkan."
                  >
                    {params.payment_failed
                      ? "Pesanan Anda sudah tersimpan, tetapi halaman pembayarannya gagal dibuka. Hubungi kami untuk menyelesaikan pembayaran, tidak perlu memesan ulang."
                      : "Pesanan Anda sudah tersimpan. Kami kemas setelah pembayaran diterima."}
                  </Show>
                </Show>
              </p>

              <div class="order-details-card">
                <div class="order-details-row">
                  <span class="order-details-label">Nomor Pesanan</span>
                  <span class="order-details-value">{order()!.order_number}</span>
                </div>
                <div class="order-details-row">
                  <span class="order-details-label">Metode Pembayaran</span>
                  <span class="order-details-value">{paymentMethodLabel(order()!.payment_method)}</span>
                </div>
                <div class="order-details-row">
                  <span class="order-details-label">Total Pembayaran</span>
                  <span class="order-details-value">{formatCurrency(order()!.grand_total)}</span>
                </div>
                <Show when={courierLabel(order()!)}>
                  <div class="order-details-row">
                    <span class="order-details-label">Kurir</span>
                    <span class="order-details-value">{courierLabel(order()!)}</span>
                  </div>
                </Show>
              </div>

              <div class="success-actions">
                <A href={orderHref()} class="btn btn-primary">Lihat pesanan</A>
                <Show
                  when={unpaid()}
                  fallback={<A href="/shop" class="btn btn-outline">Lanjut belanja</A>}
                >
                  <a
                    class="btn btn-wa"
                    href={orderHelpUrl(order()!.order_number, "saya ingin membayar")}
                    target="_blank"
                    rel="noopener noreferrer"
                  >
                    Bayar lewat WhatsApp
                  </a>
                  <button type="button" class="btn btn-outline" onClick={handleRefresh} disabled={refreshing()}>
                    {refreshing() ? "Memeriksa..." : "Cek status pembayaran"}
                  </button>
                </Show>
              </div>
            </Show>
          </div>
        </div>
      </main>
      <Footer />
    </>
  );
}
