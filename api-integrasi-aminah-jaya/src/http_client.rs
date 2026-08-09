use std::sync::OnceLock;
use std::time::Duration;

static CLIENT: OnceLock<reqwest::Client> = OnceLock::new();

/// Reqwest client bersama untuk semua pemanggilan pihak ketiga (Duitku, Biteship, webhook CMS).
/// Jangan panggil `reqwest::Client::new()` langsung di tiap request — itu membuang connection
/// pool baru tiap kali. Cukup panggil fungsi ini; klonanya murah (cuma Arc bump).
pub fn shared_client() -> reqwest::Client {
    CLIENT
        .get_or_init(|| {
            reqwest::Client::builder()
                .timeout(Duration::from_secs(20))
                .build()
                .expect("Gagal membangun HTTP client bersama")
        })
        .clone()
}
