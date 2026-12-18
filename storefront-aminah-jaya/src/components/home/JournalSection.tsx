import { A } from "@solidjs/router";
import { For, Show } from "solid-js";
import type { BlogPost } from "~/lib/catalog";
import PostCard from "./PostCard";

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
            <A href="/blog" class="btn btn-ghost btn-sm">
              Semua artikel
            </A>
          </div>

          <div class="hm-journal__grid" data-count={posts().length}>
            <For each={posts()}>{(post) => <PostCard post={post} />}</For>
          </div>
        </div>
      </section>
    </Show>
  );
}
