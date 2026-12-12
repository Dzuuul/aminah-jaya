/** Kontak & info toko yang dipakai di beberapa komponen (navbar, beranda, footer). */
export const WA_NUMBER = "62895634039130";
export const WA_DISPLAY = "+62 8956-3403-9130";
export const WA_HELP_URL = `https://wa.me/${WA_NUMBER}?text=${encodeURIComponent(
  "Halo Aminah Jaya, saya ingin bertanya tentang produk.",
)}`;
export const STORE_HOURS = "Senin–Sabtu, 08.00–21.00 WIB";
export const STORE_ADDRESS =
  "Jl. Raya Gampeng RT 01 RW 03, Gampengrejo, Kediri, Jawa Timur";

export const categoryHref = (cat: { slug?: string | null; name: string }) =>
  `/category/${cat.slug || cat.name.toLowerCase().replace(/\s+/g, "-")}`;
