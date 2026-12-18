import { A } from "@solidjs/router";
import { For, createResource } from "solid-js";
import { Phone, Mail, Camera, Globe, MapPin } from "lucide-solid";
import { fetchCatalogCategories } from "~/lib/catalog";
import { STORE_ADDRESS, WA_DISPLAY, WA_HELP_URL, categoryHref } from "~/lib/store-info";

const PAYMENTS = [
  { src: "/payments/QRIS.png", alt: "QRIS" },
  { src: "/payments/BCA.SVG", alt: "BCA" },
  { src: "/payments/MANDIRI.png", alt: "Mandiri" },
  { src: "/payments/BNI.png", alt: "BNI" },
  { src: "/payments/BRIVA.png", alt: "BRI" },
  { src: "/payments/DANA.png", alt: "DANA" },
  { src: "/payments/OVO.png", alt: "OVO" },
  { src: "/payments/SHOPEEPAY.png", alt: "ShopeePay" },
];

const COURIERS = [
  { src: "/couriers/jne-logo.svg", alt: "JNE" },
  { src: "/couriers/j&t-express-logo.svg", alt: "J&T Express" },
  { src: "/couriers/sicepat-logo.svg", alt: "SiCepat" },
  { src: "/couriers/anteraja-logo.svg", alt: "AnterAja" },
];

export default function Footer() {
  const year = new Date().getFullYear();
  const [categories] = createResource(fetchCatalogCategories);

  return (
    <footer class="site-footer">
      <div class="container">
        <div class="ft-top">
          <div class="ft-brand">
            <A href="/" class="ft-logo">
              <img src="/home/logo.webp" alt="" width="44" height="32" loading="lazy" />
              <span>Aminah Jaya</span>
            </A>
            <p>
              Produk kesehatan, busana muslim, dan perlengkapan harian untuk keluarga.
              Dikirim dari Kediri ke seluruh Indonesia.
            </p>
            <p class="ft-address">
              <MapPin size={16} aria-hidden="true" />
              <span>{STORE_ADDRESS}</span>
            </p>
          </div>

          <nav class="ft-col" aria-label="Belanja">
            <h2>Belanja</h2>
            <ul>
              <li>
                <A href="/shop">Semua produk</A>
              </li>
              <For each={(categories() || []).slice(0, 6)}>
                {(cat) => (
                  <li>
                    <A href={categoryHref(cat)}>{cat.name}</A>
                  </li>
                )}
              </For>
            </ul>
          </nav>

          <nav class="ft-col" aria-label="Bantuan">
            <h2>Bantuan</h2>
            <ul>
              <li>
                <A href="/profile?tab=orders">Lacak pesanan</A>
              </li>
              <li>
                <A href="/kebijakan-pengembalian">Pengembalian barang</A>
              </li>
              <li>
                <A href="/zona-pengguna-baru">Zona Pengguna Baru</A>
              </li>
              <li>
                <A href="/about">Tentang kami</A>
              </li>
              <li>
                <A href="/syarat-ketentuan">Syarat &amp; ketentuan</A>
              </li>
              <li>
                <A href="/kebijakan-privasi">Kebijakan privasi</A>
              </li>
            </ul>
          </nav>

          <div class="ft-col">
            <h2>Hubungi kami</h2>
            <ul class="ft-contact">
              <li>
                <a href={WA_HELP_URL} target="_blank" rel="noopener noreferrer">
                  <Phone size={16} aria-hidden="true" />
                  <span>{WA_DISPLAY}</span>
                </a>
              </li>
              <li>
                <a href="mailto:halo@aminahjaya.com">
                  <Mail size={16} aria-hidden="true" />
                  <span>halo@aminahjaya.com</span>
                </a>
              </li>
              <li>
                <a
                  href="https://www.instagram.com/aminahjaya_official?igsh=em1hNnNhOHo4MHRz"
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  <Camera size={16} aria-hidden="true" />
                  <span>Instagram: aminahjaya_official</span>
                </a>
              </li>
              <li>
                <a href="https://www.facebook.com/share/1Cqnvzgs6E/" target="_blank" rel="noopener noreferrer">
                  <Globe size={16} aria-hidden="true" />
                  <span>Facebook: Siti Aminah</span>
                </a>
              </li>
            </ul>
          </div>
        </div>

        <div class="ft-logos">
          <div>
            <h2>Pembayaran</h2>
            <ul>
              <For each={PAYMENTS}>
                {(p) => (
                  <li>
                    <img src={p.src} alt={p.alt} loading="lazy" />
                  </li>
                )}
              </For>
            </ul>
          </div>
          <div>
            <h2>Pengiriman</h2>
            <ul>
              <For each={COURIERS}>
                {(c) => (
                  <li>
                    <img src={c.src} alt={c.alt} loading="lazy" />
                  </li>
                )}
              </For>
            </ul>
          </div>
        </div>

        <div class="ft-bottom">
          <span>© {year} Aminah Jaya. Hak cipta dilindungi.</span>
        </div>
      </div>
    </footer>
  );
}
