import { createSignal, Show } from "solid-js";
import { Title } from "@solidjs/meta";
import { A } from "@solidjs/router";
import AuthLayout from "~/components/AuthLayout";
import { ApiError, forgotPassword } from "~/lib/api";
import { waUrl } from "~/lib/store-info";

const WA_RESET = waUrl("Halo Aminah Jaya, saya lupa kata sandi akun saya dan butuh bantuan.");

export default function ForgotPassword() {
  const [email, setEmail] = createSignal("");
  const [loading, setLoading] = createSignal(false);
  const [sent, setSent] = createSignal(false);
  const [error, setError] = createSignal("");

  const handleSubmit = async (e: Event) => {
    e.preventDefault();
    setLoading(true);
    setError("");
    try {
      await forgotPassword(email().trim());
      setSent(true);
    } catch (err: any) {
      setError(
        err instanceof ApiError && err.status === 503
          ? "Pengiriman e-mail sedang tidak tersedia. Hubungi kami lewat WhatsApp di bawah, kami bantu pulihkan akun Anda."
          : err.message || "Gagal mengirim tautan. Coba lagi.",
      );
    } finally {
      setLoading(false);
    }
  };

  return (
    <>
      <Title>Lupa Kata Sandi | Aminah Jaya</Title>
      <AuthLayout
        title="Lupa kata sandi"
        subtitle={
          <>
            Ingat kata sandinya? <A href="/login">Masuk</A>
          </>
        }
      >
        <Show
          when={!sent()}
          fallback={
            <p class="auth-notice" role="status">
              Bila {email()} terdaftar, tautan untuk membuat kata sandi baru sudah dikirim. Tautan berlaku 30
              menit. Periksa juga folder spam.
            </p>
          }
        >
          <Show when={error()}>
            <div class="auth-error" role="alert" style="margin-bottom: 20px;">
              <span class="material-symbols-outlined" aria-hidden="true">error</span>
              {error()}
            </div>
          </Show>
          <form onSubmit={handleSubmit}>
            <div class="form-group modern">
              <input
                type="email"
                class="form-input-modern"
                placeholder="E-mail yang terdaftar"
                aria-label="E-mail yang terdaftar"
                autocomplete="email"
                value={email()}
                onInput={(e) => setEmail(e.currentTarget.value)}
                required
              />
            </div>
            <button type="submit" class="auth-btn-modern active" disabled={loading()}>
              {loading() ? "Mengirim..." : "Kirim tautan"}
            </button>
          </form>
        </Show>
        <p class="auth-tos-modern">
          Mendaftar dengan nomor HP?{" "}
          <a href={WA_RESET} target="_blank" rel="noopener noreferrer">
            Minta bantuan lewat WhatsApp
          </a>
        </p>
      </AuthLayout>
    </>
  );
}
