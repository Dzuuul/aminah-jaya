/** Kontak & info toko yang dipakai di beberapa komponen (navbar, beranda, footer). */
export const WA_NUMBER = "62895634039130";
export const WA_DISPLAY = "+62 8956-3403-9130";
export const waUrl = (text: string) => `https://wa.me/${WA_NUMBER}?text=${encodeURIComponent(text)}`;
export const WA_HELP_URL = waUrl("Halo Aminah Jaya, saya ingin bertanya tentang produk.");
export const SITE_URL = "https://aminahjaya.com";
export const STORE_HOURS = "Senin–Sabtu, 08.00–21.00 WIB";
export const STORE_ADDRESS =
  "Jl. Raya Gampeng RT 01 RW 03, Gampengrejo, Kediri, Jawa Timur";

type CategoryRef = { slug?: string | null; name: string };
export const categorySlug = (cat: CategoryRef) =>
  cat.slug || cat.name.toLowerCase().replace(/\s+/g, "-");
export const categoryHref = (cat: CategoryRef) => `/category/${categorySlug(cat)}`;

/** Router memberi segmen URL apa adanya; slug bisa memuat karakter seperti "&" yang datang ter-encode. */
export const decodeSegment = (segment: string | undefined) => {
  try {
    return decodeURIComponent(segment || "");
  } catch {
    return segment || "";
  }
};
