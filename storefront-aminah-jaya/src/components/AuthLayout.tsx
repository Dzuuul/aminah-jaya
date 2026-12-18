import type { JSX } from "solid-js";
import { A } from "@solidjs/router";

/** Kartu di tengah halaman untuk alur akun (lupa dan ganti kata sandi). */
export default function AuthLayout(props: { title: string; subtitle: JSX.Element; children: JSX.Element }) {
  return (
    <div class="auth-layout">
      <main class="auth-page">
        <div class="auth-container" style="max-width: 450px;">
          <div class="auth-card modern">
            <div class="auth-header modern">
              <A href="/" style="display: inline-block; margin-bottom: 24px;">
                <img src="/logo_new.png" alt="Aminah Jaya" style="height: 48px; width: auto;" />
              </A>
              <h1 class="auth-title modern">{props.title}</h1>
              <p class="auth-subtitle modern">{props.subtitle}</p>
            </div>
            {props.children}
          </div>
        </div>
      </main>
    </div>
  );
}
