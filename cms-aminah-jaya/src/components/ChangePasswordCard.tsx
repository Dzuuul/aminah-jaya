import { createSignal } from "solid-js";
import { changePassword } from "../lib/api";
import { toast } from "../lib/toast";
import { PageCard } from "./ProfileComponents";

const MIN_LENGTH = 8;

export default function ChangePasswordCard() {
  const [current, setCurrent] = createSignal("");
  const [next, setNext] = createSignal("");
  const [confirm, setConfirm] = createSignal("");
  const [saving, setSaving] = createSignal(false);

  const handleSubmit = async (e: SubmitEvent) => {
    e.preventDefault();
    if (next().length < MIN_LENGTH) return toast.error(`Password baru minimal ${MIN_LENGTH} karakter`);
    if (next() !== confirm()) return toast.error("Konfirmasi password tidak sama");

    setSaving(true);
    try {
      await changePassword(current(), next());
      setCurrent("");
      setNext("");
      setConfirm("");
      toast.success("Password berhasil diganti");
    } catch (err: any) {
      toast.error(err.message || "Gagal mengganti password");
    } finally {
      setSaving(false);
    }
  };

  return (
    <PageCard title="Ganti Password" subtitle={`Minimal ${MIN_LENGTH} karakter`}>
      <form onSubmit={handleSubmit} style={{ display: "flex", "flex-direction": "column", gap: "0.875rem" }}>
        <label class="form-group">
          <span class="form-label">Password saat ini</span>
          <input class="form-input" type="password" autocomplete="current-password" required value={current()} onInput={(e) => setCurrent(e.currentTarget.value)} />
        </label>
        <label class="form-group">
          <span class="form-label">Password baru</span>
          <input class="form-input" type="password" autocomplete="new-password" required minLength={MIN_LENGTH} value={next()} onInput={(e) => setNext(e.currentTarget.value)} />
        </label>
        <label class="form-group">
          <span class="form-label">Ulangi password baru</span>
          <input class="form-input" type="password" autocomplete="new-password" required minLength={MIN_LENGTH} value={confirm()} onInput={(e) => setConfirm(e.currentTarget.value)} />
        </label>
        <div>
          <button type="submit" class="btn btn-primary" disabled={saving()}>
            {saving() ? "Menyimpan..." : "Simpan Password"}
          </button>
        </div>
      </form>
    </PageCard>
  );
}
