import { createSignal, Show, onMount } from "solid-js";
import { Title } from "@solidjs/meta";
import { A, useNavigate, useSearchParams } from "@solidjs/router";
import { loginCustomer, googleLogin } from "~/lib/api";
import { safeRedirect, startSession } from "~/lib/auth-store";

export default function Login() {
  const [step, setStep] = createSignal(1);
  const [identity, setIdentity] = createSignal("");
  const [password, setPassword] = createSignal("");
  const [loading, setLoading] = createSignal(false);
  const [error, setError] = createSignal<string | null>(null);
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  /** Tujuan setelah login ikut terbawa bila pembeli ternyata perlu mendaftar dulu. */
  const redirectQuery = () =>
    searchParams.redirect ? `?redirect=${encodeURIComponent(safeRedirect(searchParams.redirect))}` : "";
  const goNext = () => navigate(safeRedirect(searchParams.redirect), { replace: true });

  const handleNext = (e: Event) => {
    e.preventDefault();
    if (!identity()) {
      setError("Mohon masukkan email atau nomor telepon Anda.");
      return;
    }
    setError(null);
    setStep(2);
  };

  const handleLogin = async (e: Event) => {
    e.preventDefault();
    setLoading(true);
    setError(null);
    try {
      const data = await loginCustomer({ identity: identity().trim(), password: password() });
      await startSession(data);
      goNext();
    } catch (err: any) {
      const errMsg = err.message || "";
      if (
        errMsg.includes("401") ||
        errMsg.toLowerCase().includes("unauthorized") ||
        errMsg.toLowerCase().includes("invalid credentials")
      ) {
        setError("Nomor telepon/email atau password salah");
      } else {
        setError(err.message || "Gagal masuk. Periksa kembali email/nomor telepon dan kata sandi Anda.");
      }
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = (e: Event) => {
    e.preventDefault();
    if (step() === 1) {
      handleNext(e);
    } else {
      handleLogin(e);
    }
  };

  const handleGoogleSuccess = async (response: any) => {
    setLoading(true);
    setError(null);
    try {
      const data = await googleLogin(response.credential);
      await startSession(data);
      goNext();
    } catch (err: any) {
      setError(err.message || "Gagal masuk dengan Google.");
    } finally {
      setLoading(false);
    }
  };

  onMount(() => {
    // Load Google SDK
    const script = document.createElement("script");
    script.src = "https://accounts.google.com/gsi/client";
    script.async = true;
    script.defer = true;
    script.onload = () => {
      if ((window as any).google) {
        (window as any).google.accounts.id.initialize({
          client_id: import.meta.env.VITE_GOOGLE_CLIENT_ID,
          callback: handleGoogleSuccess,
        });
        (window as any).google.accounts.id.renderButton(
          document.getElementById("google-btn"),
          { theme: "outline", size: "large", width: "100%", text: "continue_with" }
        );
      }
    };
    document.head.appendChild(script);
  });

  return (
    <div class="auth-layout">
      <Title>Masuk | Aminah Jaya</Title>
      <main class="auth-page">
        <div class="auth-container" style="max-width: 450px;">
          <div class="auth-card modern">
            <div class="auth-header modern">
              <A href="/" style="display: inline-block; margin-bottom: 24px;">
                <img src="/logo_new.png" alt="Aminah Jaya" style="height: 48px; width: auto;" />
              </A>
              <h1 class="auth-title modern">Masuk</h1>
              <p class="auth-subtitle modern">
                Belum punya akun Aminah Jaya? <A href={`/register${redirectQuery()}`}>Daftar</A>
              </p>
            </div>

            <div id="google-btn" class="oauth-btn-container" style="margin-bottom: 0;"></div>

            <div class="divider-modern">
              <span>atau</span>
            </div>

            <Show when={searchParams.registered && !error()}>
              <p class="auth-notice" role="status">Akun Anda sudah dibuat. Silakan masuk.</p>
            </Show>
            <Show when={searchParams.reset && !error()}>
              <p class="auth-notice" role="status">Kata sandi sudah diganti. Masuk dengan kata sandi yang baru.</p>
            </Show>

            <Show when={error()}>
              <div class="auth-error" style="margin-bottom: 20px;">
                <span class="material-symbols-outlined">error</span>
                {error()}
              </div>
            </Show>

            <form class="auth-form" onSubmit={handleSubmit}>
              <Show when={step() === 1}>
                <div class="form-group modern">
                  <input
                    type="text"
                    class="form-input-modern"
                    id="identity"
                    placeholder="Nomor HP atau e-mail"
                    aria-label="Nomor HP atau e-mail"
                    autocomplete="username"
                    value={identity()}
                    onInput={(e) => setIdentity(e.currentTarget.value)}
                    required
                    autofocus
                  />
                </div>
                <button
                  type="submit"
                  class={`auth-btn-modern ${identity().length > 0 ? 'active' : ''}`}
                  disabled={identity().length === 0}
                >
                  Selanjutnya
                </button>
              </Show>

              <Show when={step() === 2}>
                <div class="form-group" style="margin-bottom: 16px;">
                  <div class="selected-identity-box">
                    <span class="material-symbols-outlined">account_circle</span>
                    <span>{identity()}</span>
                    <button type="button" class="btn-change-identity" onClick={() => setStep(1)}>Ubah</button>
                  </div>
                </div>
                <div class="form-group modern">
                  <div class="form-label-row">
                    <A href="/forgot-password" class="auth-link-sm" style="margin-bottom: 8px; color: var(--green-500); font-weight: 700;">Lupa kata sandi?</A>
                  </div>
                  <input
                    type="password"
                    class="form-input-modern"
                    id="password"
                    placeholder="Kata sandi"
                    aria-label="Kata sandi"
                    autocomplete="current-password"
                    value={password()}
                    onInput={(e) => setPassword(e.currentTarget.value)}
                    required
                    autofocus
                  />
                </div>

                <button
                  type="submit"
                  class={`auth-btn-modern active`}
                  disabled={loading()}
                >
                  {loading() ? "Memproses..." : "Masuk"}
                </button>
              </Show>
            </form>
          </div>
        </div>
      </main>
    </div>
  );
}
