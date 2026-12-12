import { A } from "@solidjs/router";
import { For, Show } from "solid-js";
import { ChevronLeft, ChevronRight, Zap } from "lucide-solid";
import { formatCurrency } from "~/lib/api";
import { discountPercent, type CatalogProduct, type FlashSaleData, type FlashSaleItem } from "~/lib/catalog";
import { useCountdown } from "~/lib/countdown";

const pad = (n: number) => String(n).padStart(2, "0");

export default function FlashSaleRail(props: {
  data?: FlashSaleData | null;
  products?: CatalogProduct[];
}) {
  const left = useCountdown(() => props.data?.sale?.end_at);
  let rail: HTMLDivElement | undefined;

  const hrefFor = (item: FlashSaleItem & { product_id?: string }) => {
    const slug =
      item.product_slug ||
      (props.products || []).find((p) => p.id === item.product_id || p.name === item.product_name)?.slug;
    return slug ? `/product/${slug}` : "/shop";
  };

  const remaining = (item: FlashSaleItem) => Math.max(0, item.stock_limit - item.sold_count);
  const soldPct = (item: FlashSaleItem) =>
    item.stock_limit > 0 ? Math.min(100, Math.round((item.sold_count / item.stock_limit) * 100)) : 0;

  const scroll = (dir: 1 | -1) =>
    rail?.scrollBy({ left: dir * Math.max(rail.clientWidth * 0.8, 200), behavior: "smooth" });

  return (
    <Show when={props.data && props.data.items?.length}>
      <section class="hm-section hm-flash" id="flash-sale" aria-labelledby="flash-title">
        <div class="container">
          <div class="hm-flash__box">
            <div class="hm-flash__head">
              <div class="hm-flash__titlewrap">
                <h2 class="hm-flash__title" id="flash-title">
                  <Zap size={22} fill="currentColor" aria-hidden="true" />
                  {props.data!.sale.name || "Flash sale"}
                </h2>
                <div class="hm-flash__timer" aria-label="Sisa waktu">
                  <span class="hm-flash__timer-label">Berakhir dalam</span>
                  <Show when={left().d > 0}>
                    <span class="hm-flash__unit">{left().d} hari</span>
                  </Show>
                  <span class="hm-flash__unit">{pad(left().h)}</span>:
                  <span class="hm-flash__unit">{pad(left().m)}</span>:
                  <span class="hm-flash__unit">{pad(left().s)}</span>
                </div>
              </div>
              <div class="hm-flash__nav">
                <button type="button" aria-label="Geser ke kiri" onClick={() => scroll(-1)}>
                  <ChevronLeft size={20} />
                </button>
                <button type="button" aria-label="Geser ke kanan" onClick={() => scroll(1)}>
                  <ChevronRight size={20} />
                </button>
              </div>
            </div>

            <div class="hm-flash__rail" ref={rail}>
              <For each={props.data!.items}>
                {(item) => {
                  const off = discountPercent(item.sale_price, item.original_price);
                  return (
                    <A href={hrefFor(item as any)} class="hm-flash__card">
                      <div class="hm-flash__media">
                        <img
                          src={item.product_thumbnail || "/home/logo.webp"}
                          alt={item.product_name}
                          loading="lazy"
                        />
                        <Show when={off}>
                          <span class="hm-flash__off">-{off}%</span>
                        </Show>
                      </div>
                      <div class="hm-flash__body">
                        <p class="hm-flash__name">{item.product_name}</p>
                        <p class="hm-flash__price">{formatCurrency(item.sale_price)}</p>
                        <s class="hm-flash__old">{formatCurrency(item.original_price)}</s>
                        <Show
                          when={remaining(item) > 0}
                          fallback={<p class="hm-flash__stock is-out">Stok habis</p>}
                        >
                          <div class="hm-flash__stock">
                            <span>Sisa {remaining(item)}</span>
                            <div class="hm-flash__bar" aria-hidden="true">
                              <i style={{ width: `${soldPct(item)}%` }} />
                            </div>
                          </div>
                        </Show>
                      </div>
                    </A>
                  );
                }}
              </For>
            </div>
          </div>
        </div>
      </section>
    </Show>
  );
}
