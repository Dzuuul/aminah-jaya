import { createSignal, Show } from "solid-js";
import { Meta, Title } from "@solidjs/meta";
import { A, useNavigate, useSearchParams } from "@solidjs/router";
import AuthLayout from "~/components/AuthLayout";
import { resetPassword } from "~/lib/api";
import { MIN_PASSWORD_LENGTH } from "~/lib/auth-store";

/** Dibuka dari tautan di e-mail: /reset-password?id=...&token=... */
export default function ResetPassword() {
  const [params] = useSearchParams<{ id?: string; token?: string }>();
  const navigate = useNavigate();
  const [password, setPassword] = createSignal("");
  const [confirmation, setConfirmation] = createSignal("");
  const [loading, setLoading] = createSignal(false);
  const [error, setError] = createSignal("");

  const handleSubmit = async (e: Event) => {
    e.preventDefault();
    if (password().length < MIN_PASSWORD_LENGTH) {
      setError(`Kata sandi minimal ${MIN_PASSWORD_LENGTH} karakter.`);
      return;
    }
    if (password() !== confirmation()) {
      setError("Kedua kata sandi belum sama.");
      return;
    }
    setLoading(true);
    setError("");
    try {
      await resetPassword({ id: params.id!, token: params.token!, password: password() });
      navigate("/login?reset=1", { replace: true });
    } catch (err: any) {
      setError(err.message || "Gagal mengganti kata sandi. Coba lagi.");
    } finally {
      setLoading(false);
    }
  };

  return (
    <>
      <Title>Buat Kata Sandi Baru | Aminah Jaya</Title>
      <Meta name="referrer" content="no-referrer" />
      <AuthLayout title="Kata sandi baru" subtitle="Buat kata sandi baru untuk akun Anda.">
        <Show
          when={params.id && params.token}
          fallback={
            <div class="auth-error" role="alert">
              <span class="material-symbols-outlined" aria-hidden="true">error</span>
              <span>
                Tautan ini tidak lengkap. <A href="/forgot-password">Minta tautan baru</A>.
              </span>
            </div>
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
                type="password"
                class="form-input-modern"
                placeholder="Kata sandi baru"
                aria-label="Kata sandi baru"
                autocomplete="new-password"
                minlength={MIN_PASSWORD_LENGTH}
                value={password()}
                onInput={(e) => setPassword(e.currentTarget.value)}
                required
                style="margin-bottom: 12px;"
              />
              <input
                type="password"
                class="form-input-modern"
                placeholder="Ulangi kata sandi baru"
                aria-label="Ulangi kata sandi baru"
                autocomplete="new-password"
                value={confirmation()}
                onInput={(e) => setConfirmation(e.currentTarget.value)}
                required
              />
              <p class="form-hint-modern">Minimal {MIN_PASSWORD_LENGTH} karakter.</p>
            </div>
            <button type="submit" class="auth-btn-modern active" disabled={loading()}>
              {loading() ? "Menyimpan..." : "Simpan kata sandi"}
            </button>
          </form>
          <p class="auth-tos-modern">
            Tautannya sudah kedaluwarsa? <A href="/forgot-password">Minta tautan baru</A>
          </p>
        </Show>
      </AuthLayout>
    </>
  );
}
