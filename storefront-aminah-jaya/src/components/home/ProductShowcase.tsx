import { A } from "@solidjs/router";
import { For, Show, createMemo, createSignal, onMount } from "solid-js";
import type { CatalogCategory, CatalogProduct } from "~/lib/catalog";
import { loadFavoriteIds } from "~/lib/favorites-store";
import ProductCard from "./ProductCard";

const MAX_ITEMS = 8;

export default function ProductShowcase(props: {
  products?: CatalogProduct[];
  categories?: CatalogCategory[];
  loading: boolean;
}) {
  const [active, setActive] = createSignal<string>("all");
  const [announce, setAnnounce] = createSignal("");

  onMount(() => loadFavoriteIds());

  const visible = () => (props.products || []).filter((p) => p.status !== "draft");

  /** Tab hanya untuk kategori yang punya produk, urut sesuai kategori di CMS. */
  const tabs = createMemo(() => {
    const names = new Set(visible().map((p) => p.category_name).filter(Boolean));
    const ordered = (props.categories || []).map((c) => c.name).filter((n) => names.has(n));
    const rest = [...names].filter((n) => !ordered.includes(n));
    return [...ordered, ...rest];
  });

  const shown = createMemo(() => {
    const list = visible();
    if (active() === "all") {
      const featured = list.filter((p) => p.is_featured);
      const others = list.filter((p) => !p.is_featured);
      return [...featured, ...others].slice(0, MAX_ITEMS);
    }
    return list.filter((p) => p.category_name === active()).slice(0, MAX_ITEMS);
  });

  return (
    <section class="hm-section hm-products" id="produk" aria-labelledby="produk-title">
      <div class="container">
        <div class="hm-head hm-head--tabs">
          <h2 class="hm-head__title" id="produk-title">
            Produk pilihan
          </h2>
          <Show when={tabs().length > 1}>
            <div class="hm-tabs" role="group" aria-label="Saring menurut kategori">
              <button
                type="button"
                class="hm-tab"
                aria-pressed={active() === "all"}
                onClick={() => setActive("all")}
              >
                Semua
              </button>
              <For each={tabs()}>
                {(name) => (
                  <button
                    type="button"
                    class="hm-tab"
                    aria-pressed={active() === name}
                    onClick={() => setActive(name)}
                  >
                    {name}
                  </button>
                )}
              </For>
            </div>
          </Show>
        </div>

        <Show
          when={!props.loading}
          fallback={
            <div class="hm-product-grid" aria-busy="true">
              <For each={[1, 2, 3, 4]}>{() => <div class="pcard pcard--skeleton" />}</For>
            </div>
          }
        >
          <Show
            when={shown().length > 0}
            fallback={
              <div class="hm-empty">
                <p>Produk belum bisa dimuat. Muat ulang halaman, atau buka katalog lengkap.</p>
                <A href="/shop" class="btn btn-outline btn-sm">
                  Buka katalog
                </A>
              </div>
            }
          >
            <div class="hm-product-grid">
              <For each={shown()}>
                {(product) => (
                  <ProductCard
                    product={product}
                    onFavoriteChange={(saved, name) =>
                      setAnnounce(saved ? `${name} disimpan ke wishlist` : `${name} dihapus dari wishlist`)
                    }
                  />
                )}
              </For>
            </div>
          </Show>
        </Show>

        <div class="hm-products__foot">
          <A href="/shop" class="btn btn-ghost">
            Lihat semua produk
          </A>
        </div>
        <p class="sr-only" aria-live="polite">
          {announce()}
        </p>
      </div>
    </section>
  );
}
