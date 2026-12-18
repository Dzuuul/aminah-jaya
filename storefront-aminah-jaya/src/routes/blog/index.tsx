import { For, Show, createResource } from "solid-js";
import { Meta, Title } from "@solidjs/meta";
import Navbar from "~/components/Navbar";
import Footer from "~/components/Footer";
import PostCard from "~/components/home/PostCard";
import { fetchBlogs } from "~/lib/catalog";

export default function BlogIndex() {
  const [posts] = createResource(fetchBlogs);

  return (
    <>
      <Title>Artikel &amp; Tips | Aminah Jaya</Title>
      <Meta
        name="description"
        content="Artikel dan tips seputar kesehatan, busana muslim, dan kebutuhan harian dari Aminah Jaya."
      />
      <Navbar />
      <main class="hm-section">
        <div class="container">
          <div class="hm-head">
            <h1 class="hm-head__title">Artikel &amp; tips</h1>
          </div>
          <Show
            when={posts()?.length}
            fallback={
              <div class="hm-empty">
                <p>Belum ada artikel yang bisa ditampilkan. Silakan kembali lagi nanti.</p>
              </div>
            }
          >
            <div class="hm-journal__grid" data-count={Math.min(posts()!.length, 3)}>
              <For each={posts()}>{(post) => <PostCard post={post} />}</For>
            </div>
          </Show>
        </div>
      </main>
      <Footer />
    </>
  );
}
