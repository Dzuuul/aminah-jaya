/**
 * Fetch data publik (tanpa token) untuk beranda & navbar.
 * Di browser, hasil disimpan sebentar supaya navbar dan beranda tidak
 * meminta endpoint yang sama dua kali. Di server tidak di-cache, agar
 * data tidak basi antar request.
 */
const API_URL = import.meta.env.VITE_API_URL || "http://localhost:8001";
const CACHE_TTL_MS = 60_000;

export interface CatalogProduct {
  id: string;
  slug: string;
  name: string;
  category_id?: string | null;
  category_name: string;
  price: number;
  price_compare?: number | null;
  thumbnail_url: string | null;
  subtitle: string | null;
  status: string;
  is_featured?: boolean;
  rating?: number | null;
  reviews_count?: number | null;
  sold_count?: number | string | null;
  stock?: number | null;
  created_at?: string | null;
  flash_price?: number | null;
  flash_stock?: number | null;
  flash_ends_at?: string | null;
}

export interface CatalogCategory {
  id: string;
  name: string;
  slug: string | null;
  image_url: string | null;
  description?: string | null;
  sort_order?: number;
}

export interface Banner {
  id: string;
  image_url: string;
  link_url?: string | null;
}

export interface Collection {
  id: string;
  name: string;
  slug: string;
  description?: string | null;
  products?: CatalogProduct[];
}

export interface FlashSaleItem {
  product_name: string;
  product_slug?: string | null;
  sale_price: number;
  original_price: number;
  stock_limit: number;
  sold_count: number;
  product_thumbnail: string | null;
}

export interface FlashSaleData {
  sale: { id: string; name: string; end_at: string };
  items: FlashSaleItem[];
}

export interface BlogPost {
  id: string;
  title: string;
  excerpt: string;
  image_url: string | null;
  published_at: string;
  cta_product_name?: string | null;
}

export interface BlogArticle extends BlogPost {
  content: string;
  cta_product_id?: string | null;
  cta_product_price?: number | null;
  /** Kosong bila produk yang direkomendasikan sudah tidak dijual. */
  cta_product_slug?: string | null;
}

/** Halaman baru dikirim setelah datanya lengkap, jadi API yang macet tidak boleh menahannya lama. */
const SERVER_TIMEOUT_MS = 6_000;

export const publicRequest = (path: string) =>
  fetch(
    `${API_URL}${path}`,
    typeof window === "undefined" ? { signal: AbortSignal.timeout(SERVER_TIMEOUT_MS) } : undefined,
  );

const clientCache = new Map<string, { at: number; promise: Promise<unknown> }>();

async function getData<T>(path: string, fallback: T): Promise<{ ok: boolean; data: T }> {
  try {
    const res = await publicRequest(path);
    if (!res.ok) return { ok: false, data: fallback };
    const json = await res.json();
    if (!json || json.success === false || json.data == null) {
      return { ok: false, data: fallback };
    }
    return { ok: true, data: json.data as T };
  } catch (e) {
    console.error(`Gagal memuat ${path}:`, e);
    return { ok: false, data: fallback };
  }
}

export function fetchPublic<T>(path: string, fallback: T): Promise<T> {
  if (typeof window === "undefined") {
    return getData(path, fallback).then((r) => r.data);
  }
  const hit = clientCache.get(path);
  if (hit && Date.now() - hit.at < CACHE_TTL_MS) return hit.promise as Promise<T>;

  const promise = getData(path, fallback).then((r) => {
    if (!r.ok) clientCache.delete(path); // jangan simpan kegagalan
    return r.data;
  });
  clientCache.set(path, { at: Date.now(), promise });
  return promise;
}

/** Katalog disaring di browser, jadi semua produk diambil sekaligus (default API hanya 10). */
export const fetchCatalogProducts = () =>
  fetchPublic<CatalogProduct[]>("/api/products?limit=500", []);
export const fetchCategoryProducts = (slug: string) =>
  fetchPublic<CatalogProduct[]>(
    `/api/categories/slug/${encodeURIComponent(slug)}/products`,
    [],
  );
export const fetchCatalogCategories = () =>
  fetchPublic<CatalogCategory[]>("/api/categories", []);
export const fetchCollections = () => fetchPublic<Collection[]>("/api/collections", []);
export const fetchBanners = () => fetchPublic<Banner[]>("/api/banners", []);
export const fetchActiveFlashSale = () =>
  fetchPublic<FlashSaleData | null>("/api/flash-sales/active", null);
export const fetchLatestBlogs = () => fetchPublic<BlogPost[]>("/api/blogs/latest", []);

export const fetchBlogs = () => fetchPublic<BlogPost[]>("/api/blogs?limit=100", []);
export const fetchBlog = (id: string) =>
  fetchPublic<BlogArticle | null>(`/api/blogs/${encodeURIComponent(id)}`, null);

export const dateLabel = (iso: string) =>
  new Date(iso).toLocaleDateString("id-ID", {
    day: "numeric",
    month: "long",
    year: "numeric",
    timeZone: "Asia/Jakarta",
  });

/** Harga yang ditagih sekarang, dan harga coretnya bila ada potongan. */
export const pricing = (p: Pick<CatalogProduct, "price" | "price_compare" | "flash_price">) => {
  const price = p.flash_price ?? p.price;
  const compare =
    p.flash_price != null ? Math.max(p.price, p.price_compare ?? 0) : p.price_compare;
  const off = discountPercent(price, compare);
  return { price, compare: off ? compare! : null, off, isFlash: p.flash_price != null };
};

export const isSoldOut = (p: Pick<CatalogProduct, "stock">) =>
  p.stock != null && p.stock <= 0;

export type SortKey = "newest" | "name" | "price-low" | "price-high";

export const SORT_OPTIONS: { value: SortKey; label: string }[] = [
  { value: "newest", label: "Terbaru" },
  { value: "name", label: "Nama (A-Z)" },
  { value: "price-low", label: "Harga terendah" },
  { value: "price-high", label: "Harga tertinggi" },
];

const time = (p: CatalogProduct) => Date.parse(p.created_at || "") || 0;

export const sortProducts = (list: CatalogProduct[], by: SortKey) =>
  [...list].sort((a, b) => {
    if (by === "price-low") return pricing(a).price - pricing(b).price;
    if (by === "price-high") return pricing(b).price - pricing(a).price;
    if (by === "name") return a.name.localeCompare(b.name, "id");
    return time(b) - time(a);
  });

/** Persentase potongan dari harga coret; null bila tidak ada potongan. */
export const discountPercent = (price: number, compare?: number | null) => {
  if (!compare || compare <= price) return null;
  const pct = Math.round(((compare - price) / compare) * 100);
  return pct > 0 ? pct : null;
};

export const toNumber = (v: unknown) => {
  const n = typeof v === "number" ? v : Number(v);
  return Number.isFinite(n) ? n : 0;
};
