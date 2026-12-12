import { A } from "@solidjs/router";
import { Show } from "solid-js";
import type { FlashSaleData } from "~/lib/catalog";
import { useCountdown, formatCountdown } from "~/lib/countdown";

export default function HomeHero(props: { flashSale?: FlashSaleData | null }) {
  const left = useCountdown(() => props.flashSale?.sale?.end_at);

  return (
    <section class="hm-hero" id="beranda">
      <div class="container hm-hero__inner">
        <div class="hm-hero__copy">
          <Show when={props.flashSale && left().total > 0}>
            <a href="#flash-sale" class="hm-hero__pill">
              <span class="hm-hero__pill-dot" aria-hidden="true" />
              Flash sale berakhir dalam{" "}
              <span class="hm-hero__pill-time">{formatCountdown(left())}</span>
            </a>
          </Show>

          <h1 class="hm-hero__title">
            Kebutuhan keluarga muslim, dipilih dengan teliti.
          </h1>
          <p class="hm-hero__lead">
            Minuman kolagen Laili WAITEU, susu Milkmee, busana muslim, skincare,
            sampai perlengkapan ibadah. Original, dikemas rapi, dan dikirim dari
            Kediri ke seluruh Indonesia.
          </p>

          <div class="hm-hero__actions">
            <A href="/shop" class="btn btn-primary">
              Belanja sekarang
            </A>
            <a href="#kategori" class="btn btn-ghost">
              Lihat kategori
            </a>
          </div>
        </div>

        <div class="hm-hero__visual" aria-hidden="true">
          <div class="hm-hero__disc" />
          <img
            class="hm-hero__model"
            src="/home/hero-model.webp"
            alt=""
            width="720"
            height="876"
            fetchpriority="high"
          />
          <div class="hm-hero__plinth hm-hero__plinth--tall">
            <img src="/home/milkmee.webp" alt="" width="514" height="602" />
          </div>
          <div class="hm-hero__plinth hm-hero__plinth--short">
            <img src="/home/waiteu.webp" alt="" width="520" height="603" />
          </div>
        </div>
      </div>
    </section>
  );
}
