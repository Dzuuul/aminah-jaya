import { A } from "@solidjs/router";
import { Show } from "solid-js";
import { dateLabel, type BlogPost } from "~/lib/catalog";

export default function PostCard(props: { post: BlogPost }) {
  return (
    <article class="hm-post">
      <A href={`/blog/${props.post.id}`} class="hm-post__link">
        <div class="hm-post__media">
          <Show
            when={props.post.image_url}
            fallback={
              <div class="hm-post__placeholder">
                <img src="/home/logo-light.webp" alt="" />
              </div>
            }
          >
            <img src={props.post.image_url!} alt="" loading="lazy" decoding="async" />
          </Show>
        </div>
        <div class="hm-post__body">
          <time class="hm-post__date" datetime={props.post.published_at}>
            {dateLabel(props.post.published_at)}
          </time>
          <h3 class="hm-post__title">{props.post.title}</h3>
          <p class="hm-post__excerpt">{props.post.excerpt}</p>
          <span class="hm-post__more">Baca artikel</span>
        </div>
      </A>
    </article>
  );
}
