import { A } from "@solidjs/router";
import { For, Show } from "solid-js";
import type { BlogPost } from "~/lib/catalog";

const dateLabel = (iso: string) =>
  new Date(iso).toLocaleDateString("id-ID", {
    day: "numeric",
    month: "long",
    year: "numeric",
    timeZone: "Asia/Jakarta",
  });

export default function JournalSection(props: { posts?: BlogPost[] }) {
  const posts = () => (props.posts || []).slice(0, 3);

  return (
    <Show when={posts().length > 0}>
      <section class="hm-section hm-journal" id="artikel" aria-labelledby="artikel-title">
        <div class="container">
          <div class="hm-head">
            <h2 class="hm-head__title" id="artikel-title">
              Artikel &amp; tips
            </h2>
          </div>

          <div class="hm-journal__grid" data-count={posts().length}>
            <For each={posts()}>
              {(post) => (
                <article class="hm-post">
                  <A href={`/blog/${post.id}`} class="hm-post__link">
                    <div class="hm-post__media">
                      <Show
                        when={post.image_url}
                        fallback={
                          <div class="hm-post__placeholder">
                            <img src="/home/logo-light.webp" alt="" />
                          </div>
                        }
                      >
                        <img src={post.image_url!} alt="" loading="lazy" decoding="async" />
                      </Show>
                    </div>
                    <div class="hm-post__body">
                      <time class="hm-post__date" datetime={post.published_at}>
                        {dateLabel(post.published_at)}
                      </time>
                      <h3 class="hm-post__title">{post.title}</h3>
                      <p class="hm-post__excerpt">{post.excerpt}</p>
                      <span class="hm-post__more">Baca artikel</span>
                    </div>
                  </A>
                </article>
              )}
            </For>
          </div>
        </div>
      </section>
    </Show>
  );
}
