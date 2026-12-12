import { For, Show, createSignal, onCleanup, onMount } from "solid-js";
import { ChevronLeft, ChevronRight } from "lucide-solid";
import type { Banner } from "~/lib/catalog";

const AUTOPLAY_MS = 6000;

/** Banner promo yang diatur admin di CMS (menu Banner). */
export default function PromoBanner(props: { banners?: Banner[]; loading: boolean }) {
  const [index, setIndex] = createSignal(0);
  const [paused, setPaused] = createSignal(false);
  let touchX: number | null = null;

  const list = () => props.banners || [];
  const count = () => list().length;
  const go = (i: number) => count() && setIndex(((i % count()) + count()) % count());

  onMount(() => {
    const reduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
    if (reduce) return;
    const id = setInterval(() => {
      if (!paused() && count() > 1 && document.visibilityState === "visible") go(index() + 1);
    }, AUTOPLAY_MS);
    onCleanup(() => clearInterval(id));
  });

  return (
    <section class="hm-section hm-promo" id="promo" aria-label="Promo">
      <div class="container">
        <Show
          when={!props.loading}
          fallback={<div class="hm-promo__frame hm-promo__frame--loading" />}
        >
          <Show when={count() > 0}>
            <div
              class="hm-promo__frame"
              role="region"
              aria-roledescription="carousel"
              aria-label="Banner promo"
              onMouseEnter={() => setPaused(true)}
              onMouseLeave={() => setPaused(false)}
              onFocusIn={() => setPaused(true)}
              onFocusOut={() => setPaused(false)}
              onTouchStart={(e) => (touchX = e.touches[0].clientX)}
              onTouchEnd={(e) => {
                if (touchX === null) return;
                const dx = e.changedTouches[0].clientX - touchX;
                if (Math.abs(dx) > 40) go(index() + (dx < 0 ? 1 : -1));
                touchX = null;
              }}
            >
              <div class="hm-promo__track" style={{ transform: `translateX(-${index() * 100}%)` }}>
                <For each={list()}>
                  {(banner, i) => {
                    const img = (
                      <img
                        src={banner.image_url}
                        alt={`Banner promo ${i() + 1}`}
                        loading={i() === 0 ? "eager" : "lazy"}
                        decoding="async"
                      />
                    );
                    return (
                      <div
                        class="hm-promo__slide"
                        role="group"
                        aria-roledescription="slide"
                        aria-label={`${i() + 1} dari ${count()}`}
                        aria-hidden={i() !== index()}
                      >
                        <Show when={banner.link_url} fallback={img}>
                          <a href={banner.link_url!} tabIndex={i() === index() ? 0 : -1}>
                            {img}
                          </a>
                        </Show>
                      </div>
                    );
                  }}
                </For>
              </div>

              <Show when={count() > 1}>
                <button
                  type="button"
                  class="hm-promo__arrow hm-promo__arrow--prev"
                  aria-label="Banner sebelumnya"
                  onClick={() => go(index() - 1)}
                >
                  <ChevronLeft size={22} />
                </button>
                <button
                  type="button"
                  class="hm-promo__arrow hm-promo__arrow--next"
                  aria-label="Banner berikutnya"
                  onClick={() => go(index() + 1)}
                >
                  <ChevronRight size={22} />
                </button>
              </Show>
            </div>

            <Show when={count() > 1}>
              <div class="hm-promo__dots">
                <For each={list()}>
                  {(_, i) => (
                    <button
                      type="button"
                      class="hm-promo__dot"
                      aria-label={`Tampilkan banner ${i() + 1}`}
                      aria-current={i() === index() ? "true" : undefined}
                      onClick={() => go(i())}
                    />
                  )}
                </For>
              </div>
            </Show>
          </Show>
        </Show>
      </div>
    </section>
  );
}
