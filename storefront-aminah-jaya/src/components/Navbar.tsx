import {
  createSignal,
  createResource,
  createEffect,
  For,
  Show,
  onMount,
  onCleanup,
} from "solid-js";
import { A, useNavigate } from "@solidjs/router";
import {
  Search,
  ShoppingBag,
  User as UserIcon,
  Heart,
  Menu,
  X,
  ChevronDown,
  Package,
  MapPin,
  LogOut,
  MessageCircle,
} from "lucide-solid";
import { getMeCustomer, formatCurrency, isUnauthorized } from "~/lib/api";
import {
  setShowLoginModal,
  customerProfile,
  setCustomerProfile,
  endSession,
} from "~/lib/auth-store";
import { cartCount, refetchCartCount, cartItems } from "~/lib/cart-store";
import { WA_HELP_URL, categoryHref } from "~/lib/store-info";
import {
  fetchCatalogProducts,
  fetchCatalogCategories,
  fetchCollections,
  fetchActiveFlashSale,
  sortProducts,
} from "~/lib/catalog";

const truncate = (text: string, maxLength = 30) => {
  if (!text) return "";
  if (text.length <= maxLength) return text;
  const truncated = text.slice(0, maxLength);
  const lastSpace = truncated.lastIndexOf(" ");
  return `${lastSpace > 0 ? truncated.slice(0, lastSpace) : truncated}…`;
};

export default function Navbar() {
  const navigate = useNavigate();
  const [products] = createResource(fetchCatalogProducts);
  const [categories] = createResource(fetchCatalogCategories);
  const [collections] = createResource(fetchCollections);
  const [activeFlashSale] = createResource(fetchActiveFlashSale);

  const [drawerOpen, setDrawerOpen] = createSignal(false);
  const [drawerCollectionsOpen, setDrawerCollectionsOpen] = createSignal(false);
  const [searchOpen, setSearchOpen] = createSignal(false);
  const [searchQuery, setSearchQuery] = createSignal("");
  const [scrolled, setScrolled] = createSignal(false);

  let searchInput: HTMLInputElement | undefined;
  let drawerClose: HTMLButtonElement | undefined;
  let burgerBtn: HTMLButtonElement | undefined;

  const isLoggedIn = () => !!customerProfile();
  const flashSaleName = () => activeFlashSale()?.sale?.name;

  const newestProducts = () => sortProducts(products() || [], "newest").slice(0, 5);

  const handleLogout = () => {
    endSession();
    window.location.href = "/login";
  };

  /** Fitur yang butuh akun: buka modal login bila belum masuk. */
  const requireLogin = (e: MouseEvent) => {
    if (!isLoggedIn()) {
      e.preventDefault();
      setDrawerOpen(false);
      setShowLoginModal(true);
    }
  };

  const submitSearch = (e: Event) => {
    e.preventDefault();
    const q = searchQuery().trim();
    setSearchOpen(false);
    setDrawerOpen(false);
    navigate(q ? `/shop?search=${encodeURIComponent(q)}` : "/shop");
  };

  const closeDrawer = () => setDrawerOpen(false);

  onMount(async () => {
    const onScroll = () => setScrolled(window.scrollY > 8);
    const onKey = (e: KeyboardEvent) => {
      if (e.key !== "Escape") return;
      if (searchOpen()) setSearchOpen(false);
      if (drawerOpen()) {
        setDrawerOpen(false);
        burgerBtn?.focus();
      }
    };
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    window.addEventListener("keydown", onKey);
    onCleanup(() => {
      window.removeEventListener("scroll", onScroll);
      window.removeEventListener("keydown", onKey);
      document.body.style.overflow = "";
    });

    // Profil tersimpan dipulihkan dulu (client-only), lalu diverifikasi ke API.
    const stored = localStorage.getItem("customer_profile");
    if (stored) {
      try {
        setCustomerProfile(JSON.parse(stored));
      } catch (e) {
        console.error("Failed to parse stored profile:", e);
      }
    }

    const token = localStorage.getItem("customer_token");
    if (token) {
      try {
        const user = await getMeCustomer();
        setCustomerProfile(user);
      } catch (e) {
        // Hanya sesi yang ditolak API yang diakhiri; gangguan jaringan tidak mengeluarkan akun.
        if (isUnauthorized(e)) endSession();
      }
    }

    refetchCartCount();
  });

  // Kunci scroll halaman saat drawer terbuka, dan pindahkan fokus ke dalamnya.
  createEffect(() => {
    if (typeof document === "undefined") return;
    if (drawerOpen()) {
      document.body.style.overflow = "hidden";
      requestAnimationFrame(() => drawerClose?.focus());
    } else {
      document.body.style.overflow = "";
    }
  });

  createEffect(() => {
    if (searchOpen()) requestAnimationFrame(() => searchInput?.focus());
  });

  return (
    <header class="site-header" classList={{ "is-scrolled": scrolled() }}>
      <div class="hdr-bar">
        <div class="container hdr-inner">
          <button
            ref={burgerBtn}
            type="button"
            class="hdr-icon-btn hdr-burger"
            aria-label="Buka menu"
            aria-expanded={drawerOpen()}
            aria-controls="site-drawer"
            onClick={() => setDrawerOpen(true)}
          >
            <Menu size={22} />
          </button>

          <A href="/" class="hdr-logo" aria-label="Aminah Jaya, ke beranda">
            <img src="/home/logo-light.webp" alt="" width="44" height="33" />
            <span>Aminah Jaya</span>
          </A>

          <nav class="hdr-nav" aria-label="Navigasi utama">
            <ul class="hdr-nav__list">
              <li class="hdr-nav__item has-panel">
                <A href="/shop" class="hdr-nav__link">
                  Belanja <ChevronDown size={15} aria-hidden="true" />
                </A>
                <div class="hdr-panel">
                  <div class="container hdr-panel__grid">
                    <div class="hdr-panel__col hdr-panel__col--wide">
                      <p class="hdr-panel__title">Kategori</p>
                      <ul class="hdr-cat-list">
                        <For each={categories() || []}>
                          {(cat: any) => (
                            <li>
                              <A href={categoryHref(cat)} class="hdr-cat-link">
                                <span class="hdr-cat-thumb">
                                  <Show when={cat.image_url}>
                                    <img src={cat.image_url} alt="" loading="lazy" />
                                  </Show>
                                </span>
                                {cat.name}
                              </A>
                            </li>
                          )}
                        </For>
                      </ul>
                    </div>

                    <div class="hdr-panel__col">
                      <p class="hdr-panel__title">Produk terbaru</p>
                      <ul class="hdr-text-list">
                        <For each={newestProducts()}>
                          {(product: any) => (
                            <li>
                              <A href={`/product/${product.slug}`} title={product.name}>
                                {truncate(product.name, 34)}
                              </A>
                            </li>
                          )}
                        </For>
                        <li>
                          <A href="/shop" class="hdr-text-list__more">
                            Lihat semua produk
                          </A>
                        </li>
                      </ul>
                    </div>

                    <div class="hdr-panel__col">
                      <p class="hdr-panel__title">Sedang berlangsung</p>
                      <ul class="hdr-text-list">
                        <Show
                          when={flashSaleName()}
                          fallback={<li class="hdr-muted">Belum ada promo berjalan</li>}
                        >
                          <li>
                            <A href="/#flash-sale" class="hdr-sale-link">
                              {flashSaleName()}
                            </A>
                          </li>
                        </Show>
                        <li>
                          <A href="/zona-pengguna-baru">
                            Zona Pengguna Baru <span class="hdr-new">Baru</span>
                          </A>
                        </li>
                      </ul>
                    </div>
                  </div>
                </div>
              </li>

              <li class="hdr-nav__item has-panel">
                <A href="/shop" class="hdr-nav__link">
                  Koleksi <ChevronDown size={15} aria-hidden="true" />
                </A>
                <div class="hdr-panel">
                  <div class="container hdr-panel__grid hdr-panel__grid--auto">
                    <Show
                      when={(collections() || []).length > 0}
                      fallback={<p class="hdr-muted">Koleksi belum tersedia.</p>}
                    >
                      <For each={collections() || []}>
                        {(collection: any) => (
                          <div class="hdr-panel__col">
                            <A
                              href={`/shop?collection=${collection.slug}`}
                              class="hdr-panel__title hdr-panel__title--link"
                              title={collection.name}
                            >
                              {truncate(collection.name, 28)}
                            </A>
                            <ul class="hdr-text-list">
                              <For each={(collection.products || []).slice(0, 5)}>
                                {(product: any) => (
                                  <li>
                                    <A href={`/product/${product.slug}`} title={product.name}>
                                      {truncate(product.name, 30)}
                                    </A>
                                  </li>
                                )}
                              </For>
                              <Show when={!collection.products?.length}>
                                <li class="hdr-muted">Belum ada produk</li>
                              </Show>
                            </ul>
                          </div>
                        )}
                      </For>
                    </Show>
                  </div>
                </div>
              </li>

              <li class="hdr-nav__item">
                <A href="/#promo" class="hdr-nav__link">Promo</A>
              </li>
              <li class="hdr-nav__item">
                <A href="/blog" class="hdr-nav__link">Artikel</A>
              </li>
              <li class="hdr-nav__item">
                <A href="/#tentang" class="hdr-nav__link">Tentang</A>
              </li>
            </ul>
          </nav>

          <div class="hdr-actions">
            <button
              type="button"
              class="hdr-icon-btn"
              aria-label="Cari produk"
              aria-expanded={searchOpen()}
              onClick={() => setSearchOpen(true)}
            >
              <Search size={21} />
            </button>

            <A
              href="/favorites"
              class="hdr-icon-btn hdr-desktop-only"
              aria-label="Wishlist"
              onClick={requireLogin}
            >
              <Heart size={21} />
            </A>

            <div class="hdr-cart">
              <A
                href="/cart"
                class="hdr-icon-btn"
                aria-label={
                  cartCount() > 0 ? `Keranjang, ${cartCount()} produk` : "Keranjang"
                }
                onClick={requireLogin}
              >
                <ShoppingBag size={21} />
                <Show when={cartCount() > 0}>
                  <span class="hdr-badge" aria-hidden="true">
                    {cartCount() > 99 ? "99+" : cartCount()}
                  </span>
                </Show>
              </A>

              <Show when={isLoggedIn() && cartCount() > 0}>
                <div class="hdr-dropdown hdr-dropdown--cart">
                  <div class="hdr-dropdown__head">
                    <span>Keranjang ({cartCount()})</span>
                    <A href="/cart">Buka keranjang</A>
                  </div>
                  <ul class="hdr-cart-items">
                    <For each={cartItems()}>
                      {(item) => (
                        <li>
                          <img
                            src={item.product_thumbnail || "/home/logo.webp"}
                            alt=""
                            loading="lazy"
                          />
                          <div>
                            <A href={`/product/${item.product_slug}`}>{item.product_name}</A>
                            <span>
                              {item.quantity} × {formatCurrency(item.product_price)}
                            </span>
                          </div>
                        </li>
                      )}
                    </For>
                  </ul>
                </div>
              </Show>
            </div>

            <Show
              when={isLoggedIn()}
              fallback={
                <button
                  type="button"
                  class="hdr-login hdr-desktop-only"
                  onClick={() => setShowLoginModal(true)}
                >
                  <UserIcon size={18} />
                  Masuk
                </button>
              }
            >
              <div class="hdr-profile hdr-desktop-only">
                <A href="/profile" class="hdr-icon-btn" aria-label="Akun saya">
                  <UserIcon size={21} />
                  <span class="hdr-online-dot" aria-hidden="true" />
                </A>
                <div class="hdr-dropdown hdr-dropdown--profile">
                  <div class="hdr-dropdown__greet">
                    <span>Masuk sebagai</span>
                    <strong>{customerProfile()?.name || "Pelanggan"}</strong>
                  </div>
                  <A href="/profile?tab=profile" class="hdr-menu-item">
                    <UserIcon size={17} /> Profil saya
                  </A>
                  <A href="/profile?tab=orders" class="hdr-menu-item">
                    <Package size={17} /> Pesanan saya
                  </A>
                  <A href="/favorites" class="hdr-menu-item">
                    <Heart size={17} /> Wishlist
                  </A>
                  <A href="/profile?tab=shipping" class="hdr-menu-item">
                    <MapPin size={17} /> Alamat pengiriman
                  </A>
                  <button type="button" class="hdr-menu-item is-danger" onClick={handleLogout}>
                    <LogOut size={17} /> Keluar
                  </button>
                </div>
              </div>
            </Show>
          </div>
        </div>

        {/* Bar pencarian menutupi bar navigasi saat dibuka */}
        <div class="hdr-search" classList={{ "is-open": searchOpen() }}>
          <form class="container hdr-search__form" role="search" onSubmit={submitSearch}>
            <Search size={20} aria-hidden="true" />
            <input
              ref={searchInput}
              type="search"
              name="search"
              placeholder="Cari gamis, WAITEU, skincare…"
              aria-label="Cari produk"
              value={searchQuery()}
              onInput={(e) => setSearchQuery(e.currentTarget.value)}
              tabIndex={searchOpen() ? 0 : -1}
            />
            <button
              type="button"
              class="hdr-icon-btn"
              aria-label="Tutup pencarian"
              tabIndex={searchOpen() ? 0 : -1}
              onClick={() => setSearchOpen(false)}
            >
              <X size={20} />
            </button>
          </form>
        </div>
      </div>

      {/* Drawer untuk layar < 1024px */}
      <div
        class="drawer-backdrop"
        classList={{ "is-open": drawerOpen() }}
        onClick={closeDrawer}
        aria-hidden="true"
      />
      <aside
        id="site-drawer"
        class="drawer"
        classList={{ "is-open": drawerOpen() }}
        role="dialog"
        aria-modal="true"
        aria-label="Menu"
        aria-hidden={!drawerOpen()}
        inert={!drawerOpen() ? true : undefined}
      >
        <div class="drawer__head">
          <A href="/" class="drawer__logo" onClick={closeDrawer}>
            <img src="/home/logo.webp" alt="" width="40" height="29" />
            <span>Aminah Jaya</span>
          </A>
          <button
            ref={drawerClose}
            type="button"
            class="drawer__close"
            aria-label="Tutup menu"
            onClick={closeDrawer}
          >
            <X size={22} />
          </button>
        </div>

        <div class="drawer__body">
          <form class="drawer__search" role="search" onSubmit={submitSearch}>
            <Search size={18} aria-hidden="true" />
            <input
              type="search"
              placeholder="Cari produk"
              aria-label="Cari produk"
              value={searchQuery()}
              onInput={(e) => setSearchQuery(e.currentTarget.value)}
            />
          </form>

          <p class="drawer__label">Kategori</p>
          <ul class="drawer__cats">
            <For each={categories() || []}>
              {(cat: any) => (
                <li>
                  <A href={categoryHref(cat)} onClick={closeDrawer}>
                    <span class="drawer__cat-thumb">
                      <Show when={cat.image_url}>
                        <img src={cat.image_url} alt="" loading="lazy" />
                      </Show>
                    </span>
                    {cat.name}
                  </A>
                </li>
              )}
            </For>
          </ul>

          <ul class="drawer__links">
            <li>
              <A href="/shop" onClick={closeDrawer}>Semua produk</A>
            </li>
            <Show when={(collections() || []).length > 0}>
              <li>
                <button
                  type="button"
                  class="drawer__toggle"
                  aria-expanded={drawerCollectionsOpen()}
                  onClick={() => setDrawerCollectionsOpen(!drawerCollectionsOpen())}
                >
                  Koleksi
                  <ChevronDown size={18} aria-hidden="true" />
                </button>
                <ul class="drawer__sub" classList={{ "is-open": drawerCollectionsOpen() }}>
                  <For each={collections() || []}>
                    {(collection: any) => (
                      <li>
                        <A href={`/shop?collection=${collection.slug}`} onClick={closeDrawer}>
                          {collection.name}
                        </A>
                      </li>
                    )}
                  </For>
                </ul>
              </li>
            </Show>
            <li>
              <A href="/#promo" onClick={closeDrawer}>Promo</A>
            </li>
            <li>
              <A href="/blog" onClick={closeDrawer}>Artikel</A>
            </li>
            <li>
              <A href="/#tentang" onClick={closeDrawer}>Tentang kami</A>
            </li>
            <li>
              <A href="/zona-pengguna-baru" onClick={closeDrawer}>
                Zona Pengguna Baru <span class="hdr-new">Baru</span>
              </A>
            </li>
          </ul>

          <p class="drawer__label">Akun</p>
          <Show
            when={isLoggedIn()}
            fallback={
              <div class="drawer__auth">
                <button
                  type="button"
                  class="btn btn-primary"
                  onClick={() => {
                    setDrawerOpen(false);
                    setShowLoginModal(true);
                  }}
                >
                  Masuk
                </button>
                <A href="/register" class="btn btn-outline" onClick={closeDrawer}>
                  Daftar
                </A>
              </div>
            }
          >
            <p class="drawer__greet">
              Halo, <strong>{customerProfile()?.name || "Pelanggan"}</strong>
            </p>
            <ul class="drawer__links">
              <li>
                <A href="/profile?tab=orders" onClick={closeDrawer}>Pesanan saya</A>
              </li>
              <li>
                <A href="/favorites" onClick={closeDrawer}>Wishlist</A>
              </li>
              <li>
                <A href="/cart" onClick={closeDrawer}>
                  Keranjang {cartCount() > 0 ? `(${cartCount()})` : ""}
                </A>
              </li>
              <li>
                <A href="/profile?tab=profile" onClick={closeDrawer}>Profil saya</A>
              </li>
              <li>
                <A href="/profile?tab=shipping" onClick={closeDrawer}>Alamat pengiriman</A>
              </li>
              <li>
                <button type="button" class="drawer__logout" onClick={handleLogout}>
                  Keluar
                </button>
              </li>
            </ul>
          </Show>

          <a class="drawer__help" href={WA_HELP_URL} target="_blank" rel="noopener noreferrer">
            <MessageCircle size={18} aria-hidden="true" />
            Tanya admin lewat WhatsApp
          </a>
        </div>

      </aside>
    </header>
  );
}
