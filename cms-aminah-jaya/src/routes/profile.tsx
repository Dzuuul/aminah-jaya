import { createSignal, Show } from "solid-js";
import {
  Mail, Phone, MapPin, Calendar,
  Edit, Camera, Save, X,
  ShoppingBag, Package, Star,
} from "lucide-solid";
import Layout from "../components/Layout";
import { PageCard, InfoRow, ActivityItem } from "../components/ProfileComponents";
import ChangePasswordCard from "../components/ChangePasswordCard";

export default function Profile() {
  const [editing, setEditing] = createSignal(false);
  const [name, setName]       = createSignal("Admin Aminah");
  const [email, setEmail]     = createSignal("admin@aminahjaya.com");
  const [phone, setPhone]     = createSignal("0812-3456-7890");
  const [address, setAddress] = createSignal("Jl. Raya Bogor No. 42, Jakarta Timur");
  const [bio, setBio]         = createSignal("Administrator toko Aminah Jaya — mengelola produk, pesanan, dan pelanggan dengan penuh dedikasi.");

  const stats = [
    { label: "Produk",  value: "48",  Icon: ShoppingBag, bg: "var(--color-accent)", color: "var(--color-ink)" },
    { label: "Pesanan", value: "156", Icon: Package,     bg: "var(--color-good)", color: "var(--color-ink)" },
    { label: "Rating",  value: "4.9", Icon: Star,        bg: "var(--color-surface-2)", color: "var(--color-ink)" },
  ];

  const activity = [
    { action: "Memproses pesanan",     detail: "#ORD-7238 – Rudi Hermawan",    time: "2 menit lalu"   },
    { action: "Menambahkan produk",   detail: "Sajadah Premium 120×70cm",      time: "1 jam lalu"  },
    { action: "Memperbarui stok",     detail: "Minyak Zaitun 250ml → 45 pcs",  time: "3 jam lalu" },
    { action: "Menanggapi pelanggan", detail: "Dewi Lestari – pertanyaan pesanan",   time: "5 jam lalu" },
    { action: "Memproses pesanan",     detail: "#ORD-7234 – Ahmad Fauzi",       time: "Kemarin"   },
  ];

  return (
    <Layout title="Profil">

      {/* ── Hero ──────────────────────────────────────────────── */}
      <div class="tile" style={{ padding: 0, gap: 0, overflow: "hidden" }}>

        {/* Cover */}
        <div
          style={{ height: "120px", background: "linear-gradient(135deg, var(--color-canvas-2) 0%, var(--color-canvas) 55%, var(--color-green-400) 100%)", position: "relative" }}
        >
          <div
            style={{ position: "absolute", inset: 0, opacity: 0.07, "background-image": "radial-gradient(circle, white 1.5px, transparent 1.5px)", "background-size": "24px 24px" }}
          />
        </div>

        {/* Content below cover — avatar floats up via absolute */}
        <div style={{ position: "relative", padding: "3.5rem 1.5rem 2rem 1.5rem" }}>
          {/* Avatar — absolutely positioned to overlap cover */}
          <div style={{ position: "absolute", top: "-44px", left: "2rem" }}>
            <div
              style={{ width: "88px", height: "88px", "border-radius": "50%", border: "4px solid var(--color-surface)", "background-color": "var(--color-accent)", display: "flex", "align-items": "center", "justify-content": "center", color: "var(--color-ink)", "font-weight": "700", "font-size": "1.875rem", "user-select": "none" }}
            >
              AD
            </div>
            <button
              style={{ position: "absolute", bottom: "-0.25rem", right: "-0.25rem", width: "1.75rem", height: "1.75rem", "background-color": "var(--color-green-500)", "border-radius": "50%", display: "flex", "align-items": "center", "justify-content": "center", color: "var(--color-on-canvas)", transition: "background-color 0.2s", border: "2px solid var(--color-surface)", cursor: "pointer" }}
            >
              <Camera size={13} />
            </button>
          </div>

          {/* Name + actions row */}
          <div style={{ display: "flex", "flex-wrap": "wrap", "align-items": "flex-start", "justify-content": "space-between", gap: "0.75rem" }}>
            <div>
              <div style={{ display: "flex", "align-items": "center", gap: "0.5rem", "flex-wrap": "wrap" }}>
                <h2 style={{ "font-size": "1.25rem", "font-weight": "700", color: "var(--color-ink)" }}>{name()}</h2>
                <span class="badge badge-green">Aktif</span>
              </div>
              <p style={{ "font-size": "0.875rem", color: "var(--color-muted)", "margin-top": "0.125rem" }}>Admin Super</p>
            </div>

            {/* Actions */}
            <div style={{ display: "flex", "align-items": "center", gap: "0.5rem", "flex-shrink": 0 }}>
              <Show
                when={editing()}
                fallback={
                  <button onClick={() => setEditing(true)} class="btn btn-secondary btn-sm">
                    <Edit size={15} /> Edit Profil
                  </button>
                }
              >
                <button onClick={() => setEditing(false)} class="btn btn-secondary btn-sm">
                  <X size={15} /> Batal
                </button>
                <button onClick={() => setEditing(false)} class="btn btn-primary btn-sm">
                  <Save size={15} /> Simpan
                </button>
              </Show>
            </div>
          </div>

          {/* Bio */}
          <p style={{ "font-size": "0.875rem", color: "var(--color-ink-light)", "line-height": 1.625, "margin-top": "0.75rem", "max-width": "42rem" }}>{bio()}</p>

          {/* Stat chips */}
          <div style={{ display: "flex", "flex-wrap": "wrap", gap: "0.5rem", "margin-top": "1rem" }}>
            {stats.map((s) => (
              <div
                style={{ display: "flex", "align-items": "center", gap: "0.5rem", padding: "0.5rem 0.75rem", "border-radius": "999px", "font-size": "0.75rem", "font-weight": "700", background: s.bg, color: s.color }}
              >
                <s.Icon size={14} />
                <span style={{ color: "var(--color-ink-light)", "font-weight": 500 }}>{s.label}</span>
                <span>{s.value}</span>
              </div>
            ))}
          </div>
        </div>
      </div>

      {/* ── Two-column content ───────────────────────────────── */}
      <div style={{ display: "grid", "grid-template-columns": "repeat(auto-fit, minmax(300px, 1fr))", gap: "var(--gutter)" }}>

        {/* Left 2/5 */}
        <div style={{ display: "flex", "flex-direction": "column", gap: "1.5rem", "grid-column": "span 2" }}>
          <PageCard title="Detail Kontak">
            <InfoRow label="Email"   value={email()}   icon={Mail}     editing={editing()} onInput={setEmail}   type="email" />
            <InfoRow label="Telepon" value={phone()}   icon={Phone}    editing={editing()} onInput={setPhone}   type="tel"   />
            <InfoRow label="Alamat"  value={address()}  icon={MapPin}   editing={editing()} onInput={setAddress} />
            <InfoRow label="Bergabung" value="Januari 2023" icon={Calendar} />
          </PageCard>

          <PageCard title="Tentang Saya">
            <Show
              when={editing()}
              fallback={<p style={{ "font-size": "0.875rem", color: "var(--color-ink-light)", "line-height": 1.625 }}>{bio()}</p>}
            >
              <textarea rows={5} value={bio()} onInput={(e) => setBio(e.currentTarget.value)} class="login-input" style={{ resize: "none" }} />
            </Show>
          </PageCard>

          <ChangePasswordCard />
        </div>

        {/* Right 3/5 */}
        <div style={{ display: "flex", "flex-direction": "column", gap: "1.5rem", "grid-column": "span 3" }}>
          <PageCard title="Informasi Pribadi" subtitle="Detail yang digunakan di seluruh CMS">
            <InfoRow label="Nama Lengkap"     value={name()}    editing={editing()} onInput={setName}    />
            <InfoRow label="Alamat Email"     value={email()}   editing={editing()} onInput={setEmail}   type="email" />
            <InfoRow label="Nomor Telepon"    value={phone()}   editing={editing()} onInput={setPhone}   type="tel"   />
            <InfoRow label="Alamat Lengkap"   value={address()}  editing={editing()} onInput={setAddress} />
          </PageCard>

          <PageCard title="Aktivitas Terbaru" subtitle="Tindakan terbaru Anda di sistem">
            {activity.map((a) => (
              <ActivityItem action={a.action} detail={a.detail} time={a.time} />
            ))}
          </PageCard>
        </div>

      </div>
    </Layout>
  );
}
