import { Dynamic } from "solid-js/web";
import { MapPin, Clock, MessageCircle } from "lucide-solid";
import { STORE_ADDRESS, STORE_HOURS, WA_DISPLAY, WA_HELP_URL } from "~/lib/store-info";

/** `level` 1 saat menjadi isi utama halaman Tentang. */
export default function AboutStore(props: { level?: 1 | 2 }) {
  return (
    <section class="hm-section hm-about" id="tentang" aria-labelledby="tentang-title">
      <div class="container hm-about__inner">
        <figure class="hm-about__media">
          <img
            src="/store_illustration.jpeg"
            alt="Paket pesanan Aminah Jaya yang sudah dikemas dan siap dikirim"
            width="1280"
            height="960"
            loading="lazy"
            decoding="async"
          />
        </figure>

        <div class="hm-about__copy">
          <Dynamic component={props.level === 1 ? "h1" : "h2"} class="hm-head__title" id="tentang-title">
            Toko keluarga dari Kediri
          </Dynamic>
          <p>
            Aminah Jaya menyediakan produk kesehatan, busana muslim, dan perlengkapan
            harian untuk keluarga. Setiap produk kami periksa dulu sebelum masuk etalase,
            supaya yang sampai di rumah Anda sesuai dengan yang Anda pesan.
          </p>

          <dl class="hm-about__facts">
            <div>
              <dt>
                <MapPin size={18} aria-hidden="true" /> Alamat
              </dt>
              <dd>{STORE_ADDRESS}</dd>
            </div>
            <div>
              <dt>
                <Clock size={18} aria-hidden="true" /> Jam layanan
              </dt>
              <dd>{STORE_HOURS}</dd>
            </div>
            <div>
              <dt>
                <MessageCircle size={18} aria-hidden="true" /> WhatsApp
              </dt>
              <dd>
                <a href={WA_HELP_URL} target="_blank" rel="noopener noreferrer">
                  {WA_DISPLAY}
                </a>
              </dd>
            </div>
          </dl>
        </div>
      </div>
    </section>
  );
}
