import { createResource, createSignal, Show } from "solid-js";
import { Meta, Title } from "@solidjs/meta";
import { useParams, A } from "@solidjs/router";
import { HttpStatusCode } from "@solidjs/start";
import Navbar from "~/components/Navbar";
import Footer from "~/components/Footer";
import { Share2, ArrowRight, User } from "lucide-solid";
import { formatCurrency } from "~/lib/api";
import { dateLabel, fetchBlog } from "~/lib/catalog";
import { sharePage } from "~/lib/share";
import { SITE_URL } from "~/lib/store-info";
import "./BlogDetail.css";

export default function BlogDetailPage() {
  const params = useParams();
  const [blog] = createResource(() => params.id, fetchBlog);
  const [shareNote, setShareNote] = createSignal<string | null>(null);

  return (
    <div class="blog-detail-page">
      <Navbar />

      <main>
          <Show when={blog()} fallback={
            <div class="container blog-error-container">
              <Title>Artikel Tidak Ditemukan | Aminah Jaya</Title>
              <HttpStatusCode code={404} />
              <h1 class="blog-not-found-title">Artikel Tidak Ditemukan</h1>
              <A href="/blog" class="blog-back-link">Lihat artikel lain</A>
            </div>
          }>
            <article class="blog-article">
              <Title>{`${blog()!.title} | Aminah Jaya`}</Title>
              <Meta name="description" content={blog()!.excerpt} />
              <Meta property="og:type" content="article" />
              <Meta property="og:title" content={blog()!.title} />
              <Meta property="og:description" content={blog()!.excerpt} />
              <Meta property="og:url" content={`${SITE_URL}/blog/${params.id}`} />
              <Show when={blog()!.image_url}>
                <Meta property="og:image" content={blog()!.image_url!} />
              </Show>
              {/* Hero Section */}
              <header class="blog-article-header">
                <div class="container max-w-4xl">
                  <div class="blog-header-inner">
                    <div class="blog-meta-top">
                      <span>Artikel & Wawasan</span>
                      <span class="blog-meta-dot"></span>
                      <span>{dateLabel(blog()!.published_at)}</span>
                    </div>

                    <h1 class="blog-title">
                      {blog()!.title}
                    </h1>

                    <div class="blog-author-box">
                      <div class="blog-author-avatar">
                        <User size={20} aria-hidden="true" />
                      </div>
                      <div class="blog-author-info">
                        <p class="blog-author-name">Tim Aminah Jaya</p>
                        <p class="blog-author-role">Editor & Penulis</p>
                      </div>
                    </div>
                  </div>
                </div>
              </header>

              {/* Main Image */}
              <Show when={blog()!.image_url}>
                <div class="container max-w-5xl blog-main-image-container">
                  <div class="blog-main-image-wrapper">
                    <img src={blog()!.image_url!} alt="" class="blog-main-image" />
                  </div>
                </div>
              </Show>

              {/* Content */}
              <div class="container max-w-3xl blog-content-wrapper">
                <div
                  class="blog-content"
                  innerHTML={blog()!.content}
                />

                {/* CTA Block */}
                <Show when={blog()!.cta_product_slug}>
                  <div class="blog-cta-block">
                    <div class="blog-cta-content">
                      <span class="blog-cta-badge">
                        Rekomendasi Produk
                      </span>
                      <h3 class="blog-cta-title">{blog()!.cta_product_name}</h3>
                      <p class="blog-cta-desc">Produk yang dibahas di artikel ini tersedia di toko kami.</p>
                      <div class="blog-cta-actions">
                        <A
                          href={`/product/${blog()!.cta_product_slug}`}
                          class="btn btn-primary"
                        >
                          Lihat Produk
                        </A>
                        <Show when={blog()!.cta_product_price}>
                          <span class="blog-cta-price">
                            {formatCurrency(blog()!.cta_product_price!)}
                          </span>
                        </Show>
                      </div>
                    </div>
                    <div class="blog-cta-image-box">
                      <img src="/home/logo.webp" alt="" class="blog-cta-logo-placeholder" />
                    </div>
                  </div>
                </Show>

                {/* Share & Footer Article */}
                <div class="blog-footer-actions">
                  <div class="blog-share-box">
                    <span class="blog-share-label">Bagikan:</span>
                    <div class="flex gap-2">
                      <button
                        type="button"
                        class="blog-share-btn"
                        aria-label="Bagikan artikel"
                        onClick={async () => setShareNote(await sharePage(blog()!.title))}
                      >
                        <Share2 size={18} />
                      </button>
                      <span role="status">{shareNote()}</span>
                    </div>
                  </div>
                  <A href="/blog" class="blog-nav-back">
                    <span>Artikel lain</span>
                    <ArrowRight size={16} />
                  </A>
                </div>
              </div>
            </article>
          </Show>
      </main>

      <Footer />
    </div>
  );
}
