import { Show } from "solid-js";
import { Heart, Star } from "lucide-solid";
import TransitionLink from "~/components/TransitionLink";
import { formatCurrency } from "~/lib/api";
import { isSoldOut, pricing, toNumber, type CatalogProduct } from "~/lib/catalog";
import { isFavorite, isFavoritePending, toggleFavorite } from "~/lib/favorites-store";

const compactCount = (n: number) =>
  n >= 1000 ? `${(n / 1000).toLocaleString("id-ID", { maximumFractionDigits: 1 })} rb` : String(n);

export default function ProductCard(props: {
  product: CatalogProduct;
  onFavoriteChange?: (saved: boolean, name: string) => void;
}) {
  const p = () => props.product;
  const cost = () => pricing(p());
  const reviews = () => toNumber(p().reviews_count);
  const sold = () => toNumber(p().sold_count);
  const saved = () => isFavorite(p().id);

  const onFav = async () => {
    const result = await toggleFavorite(p().id);
    if (result !== null) props.onFavoriteChange?.(result, p().name);
  };

  return (
    <article class="pcard">
      <TransitionLink
        href={`/product/${p().slug}`}
        class="pcard__link"
      >
        <div class="pcard__media" style={{ "view-transition-name": `product-img-${p().id}` }}>
          <Show
            when={p().thumbnail_url}
            fallback={<img src="/home/logo.webp" alt="" class="pcard__placeholder" />}
          >
            <img src={p().thumbnail_url!} alt={p().name} loading="lazy" decoding="async" />
          </Show>
          <Show when={isSoldOut(p())} fallback={<Show when={cost().isFlash}><span class="pcard__tag">Flash sale</span></Show>}>
            <span class="pcard__tag pcard__tag--out">Stok habis</span>
          </Show>
        </div>

        <div class="pcard__body">
          <p class="pcard__cat">{p().category_name}</p>
          <h3 class="pcard__name">{p().name}</h3>

          <Show
            when={reviews() > 0 && toNumber(p().rating) > 0}
            fallback={
              <Show when={sold() > 0}>
                <p class="pcard__meta">{compactCount(sold())} terjual</p>
              </Show>
            }
          >
            <p class="pcard__meta">
              <Star size={13} fill="currentColor" stroke-width={0} class="pcard__star" aria-hidden="true" />
              <span>
                {toNumber(p().rating).toFixed(1)} ({compactCount(reviews())} ulasan)
              </span>
              <Show when={sold() > 0}>
                <span class="pcard__meta-sep">{compactCount(sold())} terjual</span>
              </Show>
            </p>
          </Show>

          <div class="pcard__price">
            <strong>{formatCurrency(cost().price)}</strong>
            <Show when={cost().off}>
              <s>{formatCurrency(cost().compare!)}</s>
              <span class="pcard__off">-{cost().off}%</span>
            </Show>
          </div>
        </div>
      </TransitionLink>

      <button
        type="button"
        class="pcard__fav"
        classList={{ "is-saved": saved() }}
        aria-pressed={saved()}
        aria-label={saved() ? `Hapus ${p().name} dari wishlist` : `Simpan ${p().name} ke wishlist`}
        disabled={isFavoritePending(p().id)}
        onClick={onFav}
      >
        <Heart size={18} fill={saved() ? "currentColor" : "none"} />
      </button>
    </article>
  );
}
