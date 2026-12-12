import { A } from "@solidjs/router";
import { For, Show } from "solid-js";
import type { CatalogCategory } from "~/lib/catalog";
import { categoryHref } from "~/lib/store-info";

export default function CategoryGrid(props: { categories?: CatalogCategory[]; loading: boolean }) {
  return (
    <section class="hm-section hm-cats" id="kategori" aria-labelledby="kategori-title">
      <div class="container">
        <div class="hm-head">
          <h2 class="hm-head__title" id="kategori-title">
            Belanja per kategori
          </h2>
          <A href="/shop" class="hm-link">
            Semua produk
          </A>
        </div>

        <ul class="hm-cats__list">
          <Show
            when={!props.loading}
            fallback={<For each={[1, 2, 3, 4, 5]}>{() => <li class="hm-cat hm-cat--skeleton" />}</For>}
          >
            <For each={props.categories || []}>
              {(cat) => (
                <li class="hm-cat">
                  <A href={categoryHref(cat)} class="hm-cat__link">
                    <span class="hm-cat__media">
                      <Show when={cat.image_url}>
                        <img src={cat.image_url!} alt="" loading="lazy" decoding="async" />
                      </Show>
                    </span>
                    <span class="hm-cat__name">{cat.name}</span>
                  </A>
                </li>
              )}
            </For>
          </Show>
        </ul>
      </div>
    </section>
  );
}
