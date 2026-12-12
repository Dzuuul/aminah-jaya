import { A } from "@solidjs/router";
import { Truck, ShieldCheck, RotateCcw, MessageCircle } from "lucide-solid";
import { STORE_HOURS, WA_HELP_URL } from "~/lib/store-info";

export default function TrustBar() {
  return (
    <section class="hm-trust" aria-label="Layanan belanja">
      <ul class="container hm-trust__list">
        <li class="hm-trust__item">
          <Truck size={24} stroke-width={1.6} aria-hidden="true" />
          <div>
            <strong>Kirim ke seluruh Indonesia</strong>
            <span>JNE, J&amp;T, SiCepat, dan kurir lain</span>
          </div>
        </li>
        <li class="hm-trust__item">
          <ShieldCheck size={24} stroke-width={1.6} aria-hidden="true" />
          <div>
            <strong>Pembayaran aman</strong>
            <span>QRIS, virtual account, dan e-wallet</span>
          </div>
        </li>
        <li class="hm-trust__item">
          <RotateCcw size={24} stroke-width={1.6} aria-hidden="true" />
          <div>
            <strong>Tukar jika rusak atau salah kirim</strong>
            <A href="/kebijakan-pengembalian">Klaim 2×24 jam, lihat ketentuan</A>
          </div>
        </li>
        <li class="hm-trust__item">
          <MessageCircle size={24} stroke-width={1.6} aria-hidden="true" />
          <div>
            <strong>Tanya admin via WhatsApp</strong>
            <a href={WA_HELP_URL} target="_blank" rel="noopener noreferrer">
              {STORE_HOURS}
            </a>
          </div>
        </li>
      </ul>
    </section>
  );
}
