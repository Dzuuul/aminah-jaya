import { A } from "@solidjs/router";
import { For, Show } from "solid-js";
import { formatCurrency } from "~/lib/api";
import type { CatalogProduct } from "~/lib/catalog";

interface Spotlight {
  slug: string;
  tone: "sand" | "green";
  kicker: string;
  title: string;
  body: string;
  image: string;
  imageW: number;
  imageH: number;
  cta: string;
}

/** Dua produk andalan Laili. Kartu disembunyikan bila produknya tidak ada di katalog. */
const SPOTLIGHTS: Spotlight[] = [
  {
    slug: "waiteu",
    tone: "sand",
    kicker: "Laili WAITEU",
    title: "Minuman kolagen rasa delima",
    body: "Serbuk kolagen peptida ikan dengan rasa delima. Isi 150 g, bersertifikat halal dan terdaftar di BPOM.",
    image: "/home/waiteu.webp",
    imageW: 520,
    imageH: 603,
    cta: "Lihat WAITEU",
  },
  {
    slug: "laili-milkmee",
    tone: "green",
    kicker: "Laili Milkmee",
    title: "Susu campuran dengan kolostrum",
    body: "Susu bubuk campuran dengan kolostrum untuk seluruh keluarga. Isi 600 g per kotak.",
    image: "/home/milkmee.webp",
    imageW: 514,
    imageH: 602,
    cta: "Lihat Milkmee",
  },
];

export default function BrandSpotlight(props: { products?: CatalogProduct[] }) {
  const items = () =>
    SPOTLIGHTS.map((s) => ({ ...s, product: (props.products || []).find((p) => p.slug === s.slug) })).filter(
      (s) => s.product,
    );

  return (
    <Show when={items().length > 0}>
      <section class="hm-section hm-spot" aria-label="Produk andalan">
        <div class="container hm-spot__grid">
          <For each={items()}>
            {(item) => (
              <A href={`/product/${item.slug}`} class={`hm-spot__card hm-spot__card--${item.tone}`}>
                <div class="hm-spot__copy">
                  <p class="hm-spot__kicker">{item.kicker}</p>
                  <h3 class="hm-spot__title">{item.title}</h3>
                  <p class="hm-spot__body">{item.body}</p>
                  <div class="hm-spot__foot">
                    <span class="hm-spot__cta">{item.cta}</span>
                    <span class="hm-spot__price">{formatCurrency(item.product!.price)}</span>
                  </div>
                </div>
                <img
                  class="hm-spot__img"
                  src={item.image}
                  alt=""
                  width={item.imageW}
                  height={item.imageH}
                  loading="lazy"
                  decoding="async"
                />
              </A>
            )}
          </For>
        </div>
      </section>
    </Show>
  );
}
