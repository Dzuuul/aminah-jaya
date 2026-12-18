import { createSignal, Show, onMount } from "solid-js";
import { Title } from "@solidjs/meta";
import { A, useNavigate, useSearchParams } from "@solidjs/router";
import { registerCustomer, loginCustomer, googleLogin } from "~/lib/api";
import { MIN_PASSWORD_LENGTH, safeRedirect, startSession } from "~/lib/auth-store";

export default function Register() {
  const [step, setStep] = createSignal(1);
  const [identity, setIdentity] = createSignal("");
  const [name, setName] = createSignal("");
  const [password, setPassword] = createSignal("");
  const [loading, setLoading] = createSignal(false);
  const [error, setError] = createSignal<string | null>(null);
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const redirectQuery = () =>
    searchParams.redirect ? `?redirect=${encodeURIComponent(safeRedirect(searchParams.redirect))}` : "";
  const goNext = () => navigate(safeRedirect(searchParams.redirect), { replace: true });

  const handleNext = (e: Event) => {
    e.preventDefault();
    if (!identity()) {
      setError("Mohon isi nomor HP atau email Anda.");
      return;
    }
    setError(null);
    setStep(2);
  };

  const handleRegister = async (e: Event) => {
    e.preventDefault();
    if (password().length < MIN_PASSWORD_LENGTH) {
      setError(`Kata sandi minimal ${MIN_PASSWORD_LENGTH} karakter.`);
      return;
    }
    setLoading(true);
    setError(null);
    try {
      const isEmail = identity().includes("@");
      await registerCustomer({
        name: name(),
        email: isEmail ? identity() : "",
        phone: !isEmail ? identity() : "",
        password: password()
      });
    } catch (err: any) {
      setError(err.message || "Gagal mendaftar. Silakan coba lagi.");
      setLoading(false);
      return;
    }
    try {
      await startSession(await loginCustomer({ identity: identity().trim(), password: password() }));
      goNext();
    } catch {
      // Akunnya sudah jadi; yang gagal hanya masuk otomatis.
      navigate(`/login?registered=1${redirectQuery().replace("?", "&")}`);
    } finally {
      setLoading(false);
    }
  };

  const handleSubmit = (e: Event) => {
    e.preventDefault();
    if (step() === 1) {
      handleNext(e);
    } else {
      handleRegister(e);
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
          document.getElementById("google-btn-register"),
          { theme: "outline", size: "large", width: "100%", text: "continue_with" }
        );
      }
    };
    document.head.appendChild(script);
  });

  return (
    <div class="auth-layout">
      <Title>Daftar Akun | Aminah Jaya</Title>
      <main class="auth-page">
        <div class="auth-container" style="max-width: 450px;">
          <div class="auth-card modern">
            <div class="auth-header modern">
              <A href="/" style="display: inline-block; margin-bottom: 24px;">
                <img src="/logo_new.png" alt="Aminah Jaya" style="height: 48px; width: auto;" />
              </A>
              <h1 class="auth-title modern">Daftar Sekarang</h1>
              <p class="auth-subtitle modern">
                Sudah punya akun Aminah Jaya? <A href={`/login${redirectQuery()}`}>Masuk</A>
              </p>
            </div>

            <div id="google-btn-register" class="oauth-btn-container" style="margin-bottom: 0;"></div>

            <div class="divider-modern">
              <span>atau</span>
            </div>

            <Show when={error()}>
              <div class="auth-error" style="margin-bottom: 20px;">
                <span class="material-symbols-outlined">error</span>
                {error()}
              </div>
            </Show>

            <form onSubmit={handleSubmit}>
              <Show when={step() === 1}>
                <div class="form-group modern">
                  <input
                    type="text"
                    class="form-input-modern"
                    placeholder="Nomor HP atau e-mail"
                    aria-label="Nomor HP atau e-mail"
                    autocomplete="username"
                    value={identity()}
                    onInput={(e) => setIdentity(e.currentTarget.value)}
                    required
                  />
                  <p class="form-hint-modern">Pakai e-mail supaya kata sandi bisa dipulihkan sendiri bila lupa.</p>
                </div>

                <button
                  type="submit"
                  class={`auth-btn-modern ${identity().length > 0 ? 'active' : ''}`}
                  disabled={identity().length === 0}
                >
                  Daftar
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
                  <input
                    type="text"
                    class="form-input-modern"
                    placeholder="Nama lengkap"
                    aria-label="Nama lengkap"
                    autocomplete="name"
                    value={name()}
                    onInput={(e) => setName(e.currentTarget.value)}
                    required
                    style="margin-bottom: 12px;"
                  />
                  <input
                    type="password"
                    class="form-input-modern"
                    placeholder="Kata sandi"
                    aria-label="Kata sandi"
                    autocomplete="new-password"
                    minlength={MIN_PASSWORD_LENGTH}
                    value={password()}
                    onInput={(e) => setPassword(e.currentTarget.value)}
                    required
                  />
                  <p class="form-hint-modern">Minimal {MIN_PASSWORD_LENGTH} karakter.</p>
                </div>

                <button
                  type="submit"
                  class={`auth-btn-modern active`}
                  disabled={loading()}
                >
                  {loading() ? "Memproses..." : "Selesaikan Pendaftaran"}
                </button>
              </Show>
            </form>

            <div class="auth-tos-modern">
              Dengan mendaftar, saya menyetujui<br />
              <A href="/syarat-ketentuan">Syarat & Ketentuan</A> serta <A href="/kebijakan-privasi">Kebijakan Privasi Aminah Jaya</A>.
            </div>
          </div>
        </div>
      </main>
    </div>
  );
}
