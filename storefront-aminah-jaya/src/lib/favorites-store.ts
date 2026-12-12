import { createSignal } from "solid-js";
import { addFavorite, getFavorites, removeFavoriteByProduct } from "./api";
import { setShowLoginModal } from "./auth-store";

/** ID produk yang sudah ada di wishlist customer (folder mana pun). */
const [favoriteIds, setFavoriteIds] = createSignal<Set<string>>(new Set());
const [pendingIds, setPendingIds] = createSignal<Set<string>>(new Set());
let loaded = false;

const hasToken = () =>
  typeof window !== "undefined" && !!localStorage.getItem("customer_token");

export async function loadFavoriteIds(force = false) {
  if (!hasToken()) {
    setFavoriteIds(new Set<string>());
    return;
  }
  if (loaded && !force) return;
  try {
    const favs = await getFavorites();
    setFavoriteIds(new Set(favs.map((f) => f.product_id)));
    loaded = true;
  } catch (e) {
    console.error("Gagal memuat wishlist", e);
  }
}

const withPending = (id: string, on: boolean) => {
  const next = new Set(pendingIds());
  on ? next.add(id) : next.delete(id);
  setPendingIds(next);
};

/** Simpan/hapus produk dari wishlist. Mengembalikan status akhir (true = tersimpan). */
export async function toggleFavorite(productId: string): Promise<boolean | null> {
  if (!hasToken()) {
    setShowLoginModal(true);
    return null;
  }
  if (pendingIds().has(productId)) return null;

  const wasSaved = favoriteIds().has(productId);
  const optimistic = new Set(favoriteIds());
  wasSaved ? optimistic.delete(productId) : optimistic.add(productId);
  setFavoriteIds(optimistic);
  withPending(productId, true);

  try {
    if (wasSaved) await removeFavoriteByProduct(productId);
    else await addFavorite(productId);
    return !wasSaved;
  } catch (e) {
    console.error("Gagal memperbarui wishlist", e);
    const rollback = new Set(favoriteIds());
    wasSaved ? rollback.add(productId) : rollback.delete(productId);
    setFavoriteIds(rollback);
    return null;
  } finally {
    withPending(productId, false);
  }
}

export const isFavorite = (id: string) => favoriteIds().has(id);
export const isFavoritePending = (id: string) => pendingIds().has(id);
