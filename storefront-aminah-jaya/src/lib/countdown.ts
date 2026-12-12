import { createSignal, onCleanup, onMount, type Accessor } from "solid-js";

export interface TimeLeft {
  total: number;
  d: number;
  h: number;
  m: number;
  s: number;
}

const EMPTY: TimeLeft = { total: 0, d: 0, h: 0, m: 0, s: 0 };

const diff = (endAt?: string | null): TimeLeft => {
  if (!endAt) return EMPTY;
  const total = new Date(endAt).getTime() - Date.now();
  if (!Number.isFinite(total) || total <= 0) return EMPTY;
  return {
    total,
    d: Math.floor(total / 86_400_000),
    h: Math.floor((total % 86_400_000) / 3_600_000),
    m: Math.floor((total % 3_600_000) / 60_000),
    s: Math.floor((total % 60_000) / 1000),
  };
};

/**
 * Hitung mundur ke `endAt`. Hanya berjalan di browser (setelah mount),
 * jadi HTML hasil SSR tidak berbeda dengan render pertama di client.
 */
export function useCountdown(endAt: Accessor<string | null | undefined>) {
  const [left, setLeft] = createSignal<TimeLeft>(EMPTY);
  onMount(() => {
    const tick = () => setLeft(diff(endAt()));
    tick();
    const id = setInterval(tick, 1000);
    onCleanup(() => clearInterval(id));
  });
  return left;
}

const pad = (n: number) => String(n).padStart(2, "0");

export const formatCountdown = (t: TimeLeft) =>
  t.d > 0 ? `${t.d} hari ${pad(t.h)}:${pad(t.m)}:${pad(t.s)}` : `${pad(t.h)}:${pad(t.m)}:${pad(t.s)}`;
