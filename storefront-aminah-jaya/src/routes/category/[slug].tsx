import { createResource, createSignal, For, Show, createMemo } from "solid-js";
import { Meta, Title } from "@solidjs/meta";
import { useParams, A } from "@solidjs/router";
import { HttpStatusCode } from "@solidjs/start";
import Navbar from "~/components/Navbar";
import Footer from "~/components/Footer";
import ProductCard from "~/components/home/ProductCard";
import {
  SORT_OPTIONS,
  fetchCatalogCategories,
  fetchCategoryProducts,
  isSoldOut,
  pricing,
  sortProducts,
  type SortKey,
} from "~/lib/catalog";
import { categoryHref, categorySlug, decodeSegment } from "~/lib/store-info";

export default function CategoryPage() {
  const params = useParams();
  const slug = createMemo(() => decodeSegment(params.slug));
  const [products] = createResource(slug, fetchCategoryProducts);
  const [categories] = createResource(fetchCatalogCategories);

  const [sortBy, setSortBy] = createSignal<SortKey>("newest");
  const [filterStock, setFilterStock] = createSignal("all");
  const [filterPromo, setFilterPromo] = createSignal(false);

  const category = createMemo(() => categories()?.find((c) => categorySlug(c) === slug()));
  const categoryName = () =>
    category()?.name ||
    products()?.[0]?.category_name ||
    slug().split("-").map((w) => w.charAt(0).toUpperCase() + w.slice(1)).join(" ");

  /** Kategori yang tidak ada dijawab 404, bukan halaman kosong yang ikut terindeks. */
  const isUnknown = () => !!categories()?.length && !category() && !products()?.length;

  const filteredProducts = createMemo(() => {
    let list = products() || [];
    if (filterStock() === "in-stock") list = list.filter((p) => !isSoldOut(p));
    if (filterPromo()) list = list.filter((p) => pricing(p).off);
    return sortProducts(list, sortBy());
  });

  return (
    <div class="category-page">
      <Show when={isUnknown()}>
        <HttpStatusCode code={404} />
      </Show>
      <Title>{`${categoryName()} | Aminah Jaya`}</Title>
      <Meta
        name="description"
        content={category()?.description || `Belanja ${categoryName()} di Aminah Jaya. Dikirim dari Kediri ke seluruh Indonesia.`}
      />
      <Navbar />

      <main class="container category-container">
        {/* Breadcrumb */}
        <div class="breadcrumb">
          <A href="/">Beranda</A>
          <span class="separator">/</span>
          <A href="/shop">Kategori</A>
          <span class="separator">/</span>
          <span class="current">{categoryName()}</span>
        </div>

        {/* Title and Count */}
        <div class="category-header">
          <h1>{categoryName()}</h1>
          <span class="product-count">{filteredProducts().length} Produk</span>
        </div>

        {/* Categories Pills */}
        <div class="category-pills">
          <For each={categories()}>
            {(cat) => {
              const isActive = () => categorySlug(cat) === slug();
              return (
                <A href={categoryHref(cat)} class={`pill ${isActive() ? "active" : ""}`}>
                  {cat.name} {isActive() && <span class="count">{products()?.length ?? 0}</span>}
                </A>
              );
            }}
          </For>
        </div>

        {/* Filter Bar */}
        <div class="category-filter-bar">
          <div class="filter-left">
            <button class="btn-filter" style={{ "pointer-events": "none", "background": "transparent" }}>
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><polygon points="22 3 2 3 10 12.46 10 19 14 21 14 12.46 22 3"></polygon></svg>
              Filter
            </button>

            <select
              class="filter-dropdown-select"
              aria-label="Saring menurut stok"
              value={filterStock()}
              onChange={(e) => setFilterStock(e.currentTarget.value)}
              style={{ "background": "transparent", "border": "1px solid var(--border)", "border-radius": "20px", "padding": "6px 16px", "font-size": "0.85rem", "cursor": "pointer", "outline": "none", "color": "var(--ink)", "font-weight": "500" }}
            >
              <option value="all">Semua Stok</option>
              <option value="in-stock">Tersedia Saja</option>
            </select>

            <button
              class={`filter-dropdown-select ${filterPromo() ? "active" : ""}`}
              type="button"
              aria-pressed={filterPromo()}
              onClick={() => setFilterPromo(!filterPromo())}
              style={{ "background": filterPromo() ? "var(--green-50)" : "transparent", "color": filterPromo() ? "var(--green-700)" : "var(--ink)", "border": "1px solid", "border-color": filterPromo() ? "var(--green-400)" : "var(--border)", "border-radius": "20px", "padding": "6px 16px", "font-size": "0.85rem", "cursor": "pointer", "transition": "all 0.2s", "font-weight": "500" }}
            >
              Promo / Diskon
            </button>
          </div>

          <div class="filter-right">
            <span>Urutkan:</span>
            <select
              aria-label="Urutkan produk"
              value={sortBy()}
              onChange={(e) => setSortBy(e.currentTarget.value as SortKey)}
            >
              <For each={SORT_OPTIONS}>{(o) => <option value={o.value}>{o.label}</option>}</For>
            </select>
          </div>
        </div>

        {/* Product Grid */}
        <div class="prod-grid">
          <For each={filteredProducts()} fallback={<div style={{ "grid-column": "1 / -1", "text-align": "center", "padding": "60px", "color": "var(--muted)", "font-size": "16px" }}>Tidak ada produk di kategori ini.</div>}>
            {(product) => <ProductCard product={product} />}
          </For>
        </div>
      </main>

      <Footer />
    </div>
  );
}
