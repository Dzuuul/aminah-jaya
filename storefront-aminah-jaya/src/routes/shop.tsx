import { createResource, createSignal, createEffect, on, For, Show, createMemo } from "solid-js";
import { Meta, Title } from "@solidjs/meta";
import { A, useSearchParams } from "@solidjs/router";
import Navbar from "~/components/Navbar";
import Footer from "~/components/Footer";
import ProductCard from "~/components/home/ProductCard";
import { formatCurrency } from "~/lib/api";
import {
  SORT_OPTIONS,
  fetchCatalogCategories,
  fetchCatalogProducts,
  fetchCollections,
  pricing,
  sortProducts,
  type SortKey,
} from "~/lib/catalog";

const PAGE_SIZE = 24;
const PRICE_STEP = 50_000;

export default function ShopPage() {
  const [products] = createResource(fetchCatalogProducts);
  const [categories] = createResource(fetchCatalogCategories);
  const [collections] = createResource(fetchCollections);

  const [searchParams] = useSearchParams();
  const paramValue = (v: string | string[] | undefined) => (Array.isArray(v) ? v[0] : v) || "";
  const [searchQuery, setSearchQuery] = createSignal(paramValue(searchParams.search));
  // Pencarian dari header (/shop?search=...) tetap berlaku saat sudah di halaman ini.
  createEffect(() => setSearchQuery(paramValue(searchParams.search)));
  const [selectedCategory, setSelectedCategory] = createSignal<string>("all");
  const [sortBy, setSortBy] = createSignal<SortKey>("newest");
  /** null = tanpa batas harga. */
  const [maxPrice, setMaxPrice] = createSignal<number | null>(null);
  const [showFilters, setShowFilters] = createSignal(false);
  const [gridColumns, setGridColumns] = createSignal<2 | 4>(4);
  const [visibleCount, setVisibleCount] = createSignal(PAGE_SIZE);

  /** Koleksi dari menu header: /shop?collection=slug */
  const collection = createMemo(() => {
    const slug = paramValue(searchParams.collection);
    return slug ? (collections() || []).find((c) => c.slug === slug) : undefined;
  });

  const priceCeiling = createMemo(() => {
    const highest = Math.max(0, ...(products() || []).map((p) => pricing(p).price));
    return Math.max(PRICE_STEP, Math.ceil(highest / PRICE_STEP) * PRICE_STEP);
  });

  const filteredProducts = createMemo(() => {
    let list = products() || [];

    const picked = collection();
    if (picked) {
      const ids = new Set((picked.products || []).map((p) => p.id));
      list = list.filter((p) => ids.has(p.id));
    }

    const q = searchQuery().trim().toLowerCase();
    if (q) {
      list = list.filter((p) =>
        [p.name, p.category_name, p.subtitle].some((text) => text?.toLowerCase().includes(q)),
      );
    }

    if (selectedCategory() !== "all") {
      list = list.filter((p) => p.category_name === selectedCategory());
    }

    const limit = maxPrice();
    if (limit !== null) list = list.filter((p) => pricing(p).price <= limit);

    return sortProducts(list, sortBy());
  });

  // Saringan baru selalu dimulai dari awal daftar.
  createEffect(
    on([searchQuery, selectedCategory, sortBy, maxPrice, collection], () => setVisibleCount(PAGE_SIZE), {
      defer: true,
    }),
  );

  const resetFilters = () => {
    setSearchQuery("");
    setSelectedCategory("all");
    setMaxPrice(null);
  };

  return (
    <div style={{ "min-height": "100vh", background: "var(--cream)" }}>
      <Title>{collection() ? `${collection()!.name} | Aminah Jaya` : "Katalog Produk | Aminah Jaya"}</Title>
      <Meta
        name="description"
        content="Katalog lengkap Aminah Jaya: produk kesehatan, busana muslim, kosmetik, dan kebutuhan harian. Dikirim dari Kediri ke seluruh Indonesia."
      />
      <Navbar />

      <main class="container" style={{ padding: "30px 10px 60px 10px" }}>
        {/* Header Section */}
        <div class="shop-header-wrapper">
          <span class="section-label">Katalog Belanja</span>
          <Show
            when={collection()}
            fallback={
              <>
                <h1 class="section-title">Temukan Kebutuhan Anda</h1>
                <p class="section-sub">
                  Jelajahi koleksi produk kesehatan, fashion muslim, dan kebutuhan
                  harian terbaik kami.
                </p>
              </>
            }
          >
            {(picked) => (
              <>
                <h1 class="section-title">{picked().name}</h1>
                <p class="section-sub">
                  <Show when={picked().description}>{picked().description} </Show>
                  <A href="/shop">Lihat semua produk</A>
                </p>
              </>
            )}
          </Show>
        </div>

        {/* Mobile Filter Header */}
        <div class="shop-mobile-header">
          <button
            class="filter-toggle-btn"
            onClick={() => setShowFilters(!showFilters())}
            style={{ display: "flex", "align-items": "center", gap: "8px" }}
          >
            <span class="material-symbols-outlined">tune</span>
            Filter
          </button>
          <div style={{ "font-size": "0.9rem", color: "var(--muted)" }}>
            {filteredProducts().length} Produk
          </div>
          <select
            class="mobile-sort-select"
            aria-label="Urutkan produk"
            value={sortBy()}
            onChange={(e) => setSortBy(e.currentTarget.value as SortKey)}
          >
            <For each={SORT_OPTIONS}>{(o) => <option value={o.value}>{o.label}</option>}</For>
          </select>
        </div>

        <div class="shop-layout">
          {/* Sidebar Filters - Hidden on mobile, shown as modal */}
          <Show when={showFilters()} fallback={<></>}>
            <div
              class="shop-mobile-overlay"
              onClick={() => setShowFilters(false)}
            />
          </Show>

          <aside class={`shop-sidebar ${showFilters() ? "show" : ""}`}>
            <div class="filter-header-mobile">
              <h3>Filter & Pencarian</h3>
              <button
                class="close-filter-btn"
                aria-label="Tutup filter"
                onClick={() => setShowFilters(false)}
              >
                <span class="material-symbols-outlined">close</span>
              </button>
            </div>

            <div class="filter-section">
              <h3 class="filter-title">Kategori</h3>
              <div>
                <button
                  onClick={() => setSelectedCategory("all")}
                  class={`filter-btn ${selectedCategory() === "all" ? "active" : ""}`}
                >
                  Semua Produk
                </button>
                <For each={categories()}>
                  {(cat) => (
                    <button
                      onClick={() => setSelectedCategory(cat.name)}
                      class={`filter-btn ${selectedCategory() === cat.name ? "active" : ""}`}
                    >
                      {cat.name}
                    </button>
                  )}
                </For>
              </div>
            </div>

            <div class="filter-section">
              <h3 class="filter-title">Rentang Harga</h3>
              <div class="price-range-wrapper">
                <input
                  type="range"
                  min="0"
                  max={priceCeiling()}
                  step={PRICE_STEP}
                  value={maxPrice() ?? priceCeiling()}
                  aria-label="Harga tertinggi"
                  onInput={(e) => {
                    const value = Number(e.currentTarget.value);
                    setMaxPrice(value >= priceCeiling() ? null : value);
                  }}
                  class="price-input"
                />
                <div class="price-labels">
                  <span>Rp 0</span>
                  <span>{maxPrice() === null ? "Semua harga" : `Sampai ${formatCurrency(maxPrice()!)}`}</span>
                </div>
              </div>
            </div>

            <div class="filter-section">
              <h3 class="filter-title">Pencarian</h3>
              <div class="shop-search" style={{ "max-width": "100%" }}>
                <span class="material-symbols-outlined">search</span>
                <input
                  type="text"
                  placeholder="Cari produk..."
                  aria-label="Cari produk"
                  value={searchQuery()}
                  onInput={(e) => setSearchQuery(e.currentTarget.value)}
                />
              </div>
            </div>
          </aside>

          {/* Product Grid Area */}
          <div class="shop-main">
            {/* Desktop Toolbar */}
            <div class="shop-toolbar-desktop">
              <div
                style={{
                  color: "var(--muted)",
                  "font-size": "0.95rem",
                  "font-weight": "600",
                }}
              >
                Menampilkan{" "}
                <span style={{ color: "var(--ink)", "font-weight": "700" }}>
                  {filteredProducts().length}
                </span>{" "}
                Produk
              </div>

              <div class="shop-toolbar-controls">
                <div class="shop-sort">
                  <span>Urutkan:</span>
                  <select
                    aria-label="Urutkan produk"
                    value={sortBy()}
                    onChange={(e) => setSortBy(e.currentTarget.value as SortKey)}
                  >
                    <For each={SORT_OPTIONS}>{(o) => <option value={o.value}>{o.label}</option>}</For>
                  </select>
                </div>

                <div class="grid-toggle">
                  <button
                    class={`col-btn ${gridColumns() === 4 ? "active" : ""}`}
                    onClick={() => setGridColumns(4)}
                    title="4 Kolom"
                  >
                    <span class="material-symbols-outlined">grid_on</span>
                  </button>
                  <button
                    class={`col-btn ${gridColumns() === 2 ? "active" : ""}`}
                    onClick={() => setGridColumns(2)}
                    title="2 Kolom"
                  >
                    <span class="material-symbols-outlined">grid_view</span>
                  </button>
                </div>
              </div>
            </div>

            {/* Grid */}
            <div class="prod-grid" classList={{ "prod-grid--wide": gridColumns() === 2 }}>
              <For
                each={filteredProducts().slice(0, visibleCount())}
                fallback={
                  <div class="empty-state">
                    <div class="material-symbols-outlined empty-state-icon" aria-hidden="true">
                      inventory_2
                    </div>
                    <h3 class="empty-state-title">Produk tidak ditemukan</h3>
                    <p class="empty-state-desc">
                      Coba sesuaikan kata kunci atau filter pencarian Anda.
                    </p>
                    <button type="button" class="btn btn-outline btn-sm" onClick={resetFilters}>
                      Hapus semua filter
                    </button>
                  </div>
                }
              >
                {(product) => <ProductCard product={product} />}
              </For>
            </div>

            <Show when={filteredProducts().length > visibleCount()}>
              <div class="shop-more">
                <button
                  type="button"
                  class="btn btn-outline"
                  onClick={() => setVisibleCount((n) => n + PAGE_SIZE)}
                >
                  Tampilkan lebih banyak
                </button>
              </div>
            </Show>
          </div>
        </div>
      </main>

      <Footer />
    </div>
  );
}
