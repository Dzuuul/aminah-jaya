import { createSignal, createEffect, createResource, on, onCleanup, For, Show, onMount } from "solid-js";
import { Meta, Title } from "@solidjs/meta";
import { A, useParams, useNavigate } from "@solidjs/router";
import { HttpStatusCode } from "@solidjs/start";
import { MessageCircle, Share2 } from "lucide-solid";
import Navbar from "~/components/Navbar";
import Footer from "~/components/Footer";
import ProductCard from "~/components/home/ProductCard";
import {
  addToCart,
  getFavorites,
  addFavorite,
  removeFavoriteByProduct,
  getFavoriteFolders,
  formatCurrency,
  isUnauthorized,
} from "~/lib/api";
import { endSession, setShowLoginModal } from "~/lib/auth-store";
import { refetchCartCount } from "~/lib/cart-store";
import { fetchCatalogProducts, isSoldOut, pricing, publicRequest } from "~/lib/catalog";
import { formatCountdown, useCountdown } from "~/lib/countdown";
import { loadFavoriteIds } from "~/lib/favorites-store";
import { sharePage } from "~/lib/share";
import { SITE_URL, decodeSegment, waUrl } from "~/lib/store-info";
import { gsap } from "gsap";
import { ScrollTrigger } from "gsap/ScrollTrigger";

if (typeof window !== "undefined") {
  gsap.registerPlugin(ScrollTrigger);
}

// --- Types ---

type ProductCategory = "wellness" | "fashion" | "skincare" | "ibadah";

// Flag eksplisit dari CMS (product_type) — beda dengan `ProductCategory` di atas
// yang cuma mengatur label kosmetik section. Ini yang menentukan UI varian mana
// yang dipakai (warna+ukuran vs chip varian datar) dan apakah panel BPOM tampil.
type ProductType = "fashion" | "food_beverage" | "general";

type ProductColor = {
  name: string;
  imageUrl: string;
};

type Ingredient = {
  name: string;
  desc: string;
};

type HowTo = {
  num: number;
  text: string;
};

type Benefit = {
  name: string;
  icon: string;
};

type Product = {
  id: string;
  slug: string;
  name: string;
  subtitle?: string;
  category: ProductCategory;
  categoryName: string;
  price: number;
  /** Harga coret; null bila tidak ada potongan. */
  originalPrice: number | null;
  discount: number | null;
  stock: number;
  flash: { stock: number; endsAt: string } | null;
  soldCount: string;
  images: string[];
  certifications: string[];
  variants: string[];
  productType: ProductType;
  colors: ProductColor[];
  sizes: string[];
  bpomNumber?: string;
  netWeight?: string;
  expiryInfo?: string;
  desc: string;
  ingredients: Ingredient[];
  howToUse: HowTo[];
  story: {
    heading: string;
    subheading: string;
    image: string;
    image_mobile?: string;
  };
  macro: {
    title: string;
    desc: string;
    image: string;
    specs: { icon: string; name: string; desc: string }[];
  };
  benefits: Benefit[];
  dosage: { goal: string; dose: string; duration: string; time: string }[];
  waText: string;
};

// --- Category Config ---

type CategoryConfig = {
  variantLabel: string;
  ingredientLabel: string;
  howToLabel: string;
  tableTitle: string;
  tableDesc: string;
  tableHeaders: [string, string, string, string];
  macroLabel: string;
  ingredientIcon: string;
  storyHeadingReplace?: { from: string; to: string }[];
  macroTitleReplace?: { from: string; to: string }[];
};

const CATEGORY_CONFIG: Record<string, CategoryConfig> = {
  wellness: {
    variantLabel: "Pilih Varian",
    ingredientLabel: "Kandungan",
    howToLabel: "Cara Pakai",
    tableTitle: "Panduan Konsumsi & Dosis",
    tableDesc: "Pastikan Anda mengonsumsi sesuai kebutuhan dan anjuran.",
    tableHeaders: ["Tujuan", "Dosis Harian", "Durasi", "Waktu/Keterangan"],
    macroLabel: "Premium Formula",
    ingredientIcon: "✨",
    storyHeadingReplace: [
      { from: "Graceful", to: "<em>Graceful</em>" },
      { from: "Inside Out", to: "<em>Inside Out</em>" },
    ],
    macroTitleReplace: [{ from: "Presisi", to: "<em>Presisi</em>" }],
  },
  skincare: {
    variantLabel: "Pilih Ukuran",
    ingredientLabel: "Bahan Aktif",
    howToLabel: "Cara Pemakaian",
    tableTitle: "Panduan Pemakaian Sesuai Jenis Kulit",
    tableDesc: "Gunakan produk sesuai jenis kulit dan rutinitas skincare kamu.",
    tableHeaders: ["Jenis Kulit", "Frekuensi", "Tahap Pemakaian", "Keterangan"],
    macroLabel: "Skincare Science",
    ingredientIcon: "🌿",
    storyHeadingReplace: [{ from: "Glow", to: "<em>Glow</em>" }],
    macroTitleReplace: [{ from: "Formula", to: "<em>Formula</em>" }],
  },
  fashion: {
    variantLabel: "Pilih Warna",
    ingredientLabel: "Material",
    howToLabel: "Perawatan",
    tableTitle: "Panduan Ukuran (Size Chart)",
    tableDesc: "Pastikan Anda memilih ukuran yang tepat sesuai tubuh.",
    tableHeaders: ["Ukuran", "Lingkar Dada", "Panjang Baju", "Keterangan"],
    macroLabel: "Design Philosophy",
    ingredientIcon: "🧵",
    storyHeadingReplace: [{ from: "Style", to: "<em>Style</em>" }],
    macroTitleReplace: [{ from: "Detail", to: "<em>Detail</em>" }],
  },
  ibadah: {
    variantLabel: "Pilih Ukuran/Warna",
    ingredientLabel: "Material & Bahan",
    howToLabel: "Panduan Perawatan",
    tableTitle: "Panduan Ukuran & Spesifikasi",
    tableDesc:
      "Pilih ukuran dan spesifikasi yang sesuai kebutuhan ibadah Anda.",
    tableHeaders: ["Ukuran", "Dimensi", "Berat", "Keterangan"],
    macroLabel: "Crafted with Care",
    ingredientIcon: "🕌",
    storyHeadingReplace: [{ from: "Khusyuk", to: "<em>Khusyuk</em>" }],
    macroTitleReplace: [{ from: "Kualitas", to: "<em>Kualitas</em>" }],
  },
};

const getCategoryConfig = (cat: string): CategoryConfig =>
  CATEGORY_CONFIG[cat] ?? CATEGORY_CONFIG["fashion"];

const applyReplaces = (
  text: string,
  replaces?: { from: string; to: string }[],
): string => {
  if (!replaces) return text;
  return replaces.reduce((acc, r) => acc.replace(r.from, r.to), text);
};

// --- API Fetch ---

const mapCategory = (name: string = ""): ProductCategory => {
  const n = name.toLowerCase();
  if (
    n.includes("skincare") ||
    n.includes("kecantikan") ||
    n.includes("beauty")
  )
    return "skincare";
  if (
    n.includes("ibadah") ||
    n.includes("muslim") ||
    n.includes("sajadah") ||
    n.includes("mukena") ||
    n.includes("tasbih") ||
    n.includes("quran")
  )
    return "ibadah";
  if (
    n.includes("fashion") ||
    n.includes("pakaian") ||
    n.includes("baju") ||
    n.includes("kaos") ||
    n.includes("celana")
  )
    return "fashion";
  return "wellness";
};

/** `failed` memisahkan gangguan server dari produk yang memang tidak ada (404). */
type ProductResult = { product: Product | null; failed: boolean };

const fetchProductBySlug = async (slug: string): Promise<ProductResult> => {
  try {
    const res = await publicRequest(`/api/products/slug/${encodeURIComponent(slug)}`);
    if (res.status === 404) return { product: null, failed: false };
    const json = await res.json();
    if (!res.ok || !json.success) return { product: null, failed: true };
    return { product: toProduct(json.data), failed: false };
  } catch (e) {
    console.error("Gagal memuat produk", e);
    return { product: null, failed: true };
  }
};

const toProduct = (p: any): Product => {
  const cost = pricing(p);
  return {
    id: p.id,
    slug: p.slug,
    name: p.name,
    subtitle: p.subtitle,
    category: mapCategory(p.category_name),
    categoryName: p.category_name,
    price: cost.price,
    originalPrice: cost.compare,
    discount: cost.off,
    stock: p.stock,
    flash:
      p.flash_price != null && p.flash_ends_at
        ? { stock: p.flash_stock ?? p.stock, endsAt: p.flash_ends_at }
        : null,
    soldCount: String(p.sold_count || "0"),
    images: p.images?.length
      ? p.images.map((img: any) => img.url)
      : p.thumbnail_url
        ? [p.thumbnail_url]
        : [],
    certifications: p.certifications || [],
    variants: p.variants_chips || [],
    productType: (p.product_type || "general") as ProductType,
    colors: (p.colors || []).map((c: any) => ({
      name: c.name,
      imageUrl: c.image_url,
    })),
    sizes: p.sizes || [],
    bpomNumber: p.bpom_number || undefined,
    netWeight: p.net_weight || undefined,
    expiryInfo: p.expiry_info || undefined,
    desc: p.description || p.subtitle || "",
    ingredients: p.ingredients || [],
    howToUse: p.how_to_use || [],
    story: p.story || { heading: "", subheading: "", image: "" },
    macro: p.macro_detail || { title: "", desc: "", image: "", specs: [] },
    benefits: p.benefits || [],
    dosage: p.dosage || [],
    waText: p.wa_message_template || `Halo, saya ingin memesan ${p.name}.`,
  };
};

// --- Sub-Components ---

const Breadcrumb = (props: { name: string }) => (
  <div class="pd-container">
    <div class="breadcrumb">
      <A href="/">Beranda</A>
      <span class="material-symbols-outlined breadcrumb-chevron">
        chevron_right
      </span>
      <A href="/shop">Katalog</A>
      <span class="material-symbols-outlined breadcrumb-chevron">
        chevron_right
      </span>
      <span class="breadcrumb-current">{props.name}</span>
    </div>
  </div>
);

const Gallery = (props: {
  images: string[];
  certs: string[];
  id: string;
  name: string;
  forcedImage?: () => string | undefined;
}) => {
  const [activeImg, setActiveImg] = createSignal(props.images[0] || "/home/logo.webp");

  // Saat warna dipilih di ProductInfo, paksa gambar utama ganti ke foto warna itu
  createEffect(() => {
    const forced = props.forcedImage?.();
    if (forced) setActiveImg(forced);
  });

  return (
    <div class="pd-gallery-wrap">
      <div class="pd-main-img" style={{ "view-transition-name": `product-img-${props.id}` }}>
        <img src={activeImg()} alt={props.name} classList={{ "pd-main-placeholder": props.images.length === 0 }} />
      </div>
      <Show when={props.images.length > 1}>
        <div class="pd-thumb-col">
          <For each={props.images}>
            {(img, i) => (
              <button
                type="button"
                class={`pd-thumb ${activeImg() === img ? "active" : ""}`}
                aria-label={`Foto ${i() + 1} dari ${props.images.length}`}
                aria-pressed={activeImg() === img}
                onClick={() => setActiveImg(img)}
              >
                <img src={img} alt="" class="pd-thumb-img" loading="lazy" />
              </button>
            )}
          </For>
        </div>
      </Show>
      <Show when={props.certs.length > 0}>
        <div class="cert-strip">
          <span class="pd-cert-label">Sertifikasi:</span>
          <For each={props.certs}>
            {(cert) => <span class="cert-pill">{cert}</span>}
          </For>
        </div>
      </Show>
    </div>
  );
};

const ProductInfo = (props: {
  product: Product;
  onAction: (msg: string) => void;
  onColorChange?: (imageUrl: string | undefined) => void;
}) => {
  const navigate = useNavigate();
  const config = () => getCategoryConfig(props.product.category);
  const soldOut = () => isSoldOut(props.product);
  const flashLeft = useCountdown(() => props.product.flash?.endsAt);

  const handleShare = async () => {
    const note = await sharePage(props.product.name);
    if (note) props.onAction(note);
  };

  // Fashion (produk dengan data warna/ukuran terstruktur) pakai selector warna+ukuran
  // terpisah; produk lain (food_beverage/general, atau fashion lama tanpa data warna)
  // tetap pakai chip varian datar seperti sebelumnya.
  const useStructuredVariant = () =>
    props.product.productType === "fashion" &&
    (props.product.colors.length > 0 || props.product.sizes.length > 0);

  const [variant, setVariant] = createSignal(props.product.variants[0]);
  const [selectedColor, setSelectedColor] = createSignal<
    ProductColor | undefined
  >(props.product.colors[0]);
  const [selectedSize, setSelectedSize] = createSignal<string | undefined>(
    props.product.sizes[0],
  );
  const [qty, setQty] = createSignal(1);
  const [adding, setAdding] = createSignal(false);

  const handleSelectColor = (color: ProductColor) => {
    setSelectedColor(color);
    props.onColorChange?.(color.imageUrl);
  };

  // Label varian yang dikirim ke keranjang/favorit/order — gabungan warna+ukuran
  // untuk produk fashion, atau chip varian datar untuk produk lainnya.
  const variantLabel = (): string | undefined => {
    if (useStructuredVariant()) {
      const parts = [selectedColor()?.name, selectedSize()].filter(
        (v): v is string => !!v,
      );
      return parts.length > 0 ? parts.join(", ") : undefined;
    }
    return variant();
  };

  const validateVariantSelection = (): boolean => {
    if (!useStructuredVariant()) return true;
    if (props.product.colors.length > 0 && !selectedColor()) {
      props.onAction("Pilih warna terlebih dahulu");
      return false;
    }
    if (props.product.sizes.length > 0 && !selectedSize()) {
      props.onAction("Pilih ukuran terlebih dahulu");
      return false;
    }
    return true;
  };

  // Favorites logic
  const [isFavorited, setIsFavorited] = createSignal(false);
  const [userFolders, setUserFolders] = createSignal<string[]>([]);
  const [productFolders, setProductFolders] = createSignal<string[]>([]);
  const [showFavModal, setShowFavModal] = createSignal(false);
  const [newFolderName, setNewFolderName] = createSignal("");
  const [loadingFav, setLoadingFav] = createSignal(false);

  const checkFavoriteStatus = async () => {
    const token = localStorage.getItem("customer_token");
    if (!token) return;
    try {
      const favorites = await getFavorites();
      const match = favorites.filter(
        (f: any) => f.product_id === props.product.id,
      );
      setIsFavorited(match.length > 0);
      setProductFolders(match.map((f: any) => f.folder_name));

      const folders = await getFavoriteFolders();
      if (!folders.includes("Favorit Saya")) {
        setUserFolders(["Favorit Saya", ...folders]);
      } else {
        setUserFolders(folders);
      }
    } catch (e) {
      console.error("Error fetching favorites", e);
    }
  };

  onMount(() => {
    checkFavoriteStatus();
    if (selectedColor()) props.onColorChange?.(selectedColor()!.imageUrl);
  });

  const handleFavoriteClick = async () => {
    const token = localStorage.getItem("customer_token");
    if (!token) {
      setShowLoginModal(true);
      return;
    }
    setLoadingFav(true);
    try {
      const folders = await getFavoriteFolders();
      if (!folders.includes("Favorit Saya")) {
        setUserFolders(["Favorit Saya", ...folders]);
      } else {
        setUserFolders(folders);
      }
      setShowFavModal(true);
    } catch (e) {
      console.error(e);
    } finally {
      setLoadingFav(false);
    }
  };

  const toggleFolderFavorite = async (folderName: string) => {
    const isCurrentlyInFolder = productFolders().includes(folderName);
    try {
      if (isCurrentlyInFolder) {
        await removeFavoriteByProduct(props.product.id, folderName);
        props.onAction(`Dihapus dari folder "${folderName}"`);
      } else {
        if (!validateVariantSelection()) return;
        await addFavorite(props.product.id, folderName, variantLabel());
        props.onAction(`Ditambahkan ke folder "${folderName}"`);
      }
      await Promise.all([checkFavoriteStatus(), loadFavoriteIds(true)]);
    } catch (e: any) {
      props.onAction(`Gagal memperbarui favorit: ${e.message}`);
    }
  };

  const handleCreateFolder = async (e: Event) => {
    e.preventDefault();
    const name = newFolderName().trim();
    if (!name) return;
    if (!validateVariantSelection()) return;
    try {
      await addFavorite(props.product.id, name, variantLabel());
      props.onAction(`Ditambahkan ke folder baru "${name}"`);
      setNewFolderName("");
      await Promise.all([checkFavoriteStatus(), loadFavoriteIds(true)]);
    } catch (e: any) {
      props.onAction(`Gagal membuat folder: ${e.message}`);
    }
  };

  const isLoggedIn = () => {
    if (localStorage.getItem("customer_token")) return true;
    setShowLoginModal(true);
    return false;
  };

  const reportCartError = (e: unknown) => {
    if (isUnauthorized(e)) {
      endSession();
      setShowLoginModal(true);
      return;
    }
    props.onAction(e instanceof Error ? e.message : "Gagal menambahkan ke keranjang. Coba lagi.");
  };

  const handleAddToCart = async () => {
    if (!isLoggedIn()) return;
    if (!validateVariantSelection()) return;
    setAdding(true);
    try {
      await addToCart(props.product.id, qty(), variantLabel());
      await refetchCartCount();
      props.onAction(
        `${props.product.name} berhasil ditambahkan ke keranjang!`,
      );
    } catch (e) {
      reportCartError(e);
    } finally {
      setAdding(false);
    }
  };

  const handleBuyNow = async () => {
    if (!isLoggedIn()) return;
    if (!validateVariantSelection()) return;
    setAdding(true);
    try {
      await addToCart(props.product.id, qty(), variantLabel());
      await refetchCartCount();
      navigate("/checkout");
    } catch (e) {
      reportCartError(e);
    } finally {
      setAdding(false);
    }
  };

  return (
    <div class="pd-info">
      <span class="pd-label">{props.product.categoryName}</span>
      <h1 class="pd-title">{props.product.name}</h1>
      <Show when={props.product.subtitle}>
        <p class="pd-subtitle">{props.product.subtitle}</p>
      </Show>

      <Show when={props.product.soldCount !== "0"}>
        <div class="rating-row">
          <span class="sold-pill">{props.product.soldCount} terjual</span>
        </div>
      </Show>

      <div class="pd-price-block">
        <Show when={props.product.flash && flashLeft().total > 0}>
          <p class="pd-flash">
            <strong>Flash sale</strong>
            <span>Berakhir dalam {formatCountdown(flashLeft())}</span>
            <span>Sisa {props.product.flash!.stock}</span>
          </p>
        </Show>
        <Show when={props.product.originalPrice}>
          <div class="pd-price-old">{formatCurrency(props.product.originalPrice!)}</div>
        </Show>
        <div class="pd-price-row">
          <span class="pd-price">{formatCurrency(props.product.price)}</span>
          <Show when={props.product.discount}>
            <span class="pd-discount-badge">-{props.product.discount}%</span>
          </Show>
        </div>
      </div>

      {/* Variant Selector */}
      <Show
        when={useStructuredVariant()}
        fallback={
          <Show when={props.product.variants.length > 0}>
            <div class="field-block">
              <span class="field-label">{config().variantLabel}</span>
              <div class="chip-row">
                <For each={props.product.variants}>
                  {(v) => (
                    <button
                      class={`chip ${variant() === v ? "active" : ""}`}
                      onClick={() => setVariant(v)}
                    >
                      {v}
                    </button>
                  )}
                </For>
              </div>
            </div>
          </Show>
        }
      >
        <Show when={props.product.colors.length > 0}>
          <div class="field-block">
            <span class="field-label">Pilih Warna{selectedColor() ? `: ${selectedColor()!.name}` : ""}</span>
            <div class="chip-row color-swatch-row">
              <For each={props.product.colors}>
                {(color) => (
                  <button
                    type="button"
                    class={`color-swatch ${selectedColor()?.name === color.name ? "active" : ""}`}
                    title={color.name}
                    onClick={() => handleSelectColor(color)}
                  >
                    <img src={color.imageUrl} alt={color.name} />
                  </button>
                )}
              </For>
            </div>
          </div>
        </Show>

        <Show when={props.product.sizes.length > 0}>
          <div class="field-block">
            <span class="field-label">Pilih Ukuran</span>
            <div class="chip-row">
              <For each={props.product.sizes}>
                {(size) => (
                  <button
                    type="button"
                    class={`chip ${selectedSize() === size ? "active" : ""}`}
                    onClick={() => setSelectedSize(size)}
                  >
                    {size}
                  </button>
                )}
              </For>
            </div>
          </div>
        </Show>
      </Show>

      {/* Info Legalitas Produk (BPOM, netto, masa simpan) — khusus produk makanan/minuman */}
      <Show
        when={
          props.product.productType === "food_beverage" &&
          (props.product.bpomNumber ||
            props.product.netWeight ||
            props.product.expiryInfo)
        }
      >
        <div class="field-block food-info-box">
          <span class="field-label">Informasi Legalitas & Kemasan</span>
          <div class="food-info-list">
            <Show when={props.product.bpomNumber}>
              <div class="food-info-row">
                <span class="food-info-key">No. Registrasi BPOM</span>
                <span class="food-info-val">{props.product.bpomNumber}</span>
              </div>
            </Show>
            <Show when={props.product.netWeight}>
              <div class="food-info-row">
                <span class="food-info-key">Netto / Berat Bersih</span>
                <span class="food-info-val">{props.product.netWeight}</span>
              </div>
            </Show>
            <Show when={props.product.expiryInfo}>
              <div class="food-info-row">
                <span class="food-info-key">Masa Simpan</span>
                <span class="food-info-val">{props.product.expiryInfo}</span>
              </div>
            </Show>
          </div>
        </div>
      </Show>

      <div class="field-block">
        <span class="field-label">Jumlah</span>
        <div class="qty-row">
          <div class="qty-ctrl">
            <button
              type="button"
              class="qty-btn"
              aria-label="Kurangi jumlah"
              disabled={qty() <= 1}
              onClick={() => setQty(qty() - 1)}
            >
              −
            </button>
            <div class="qty-num" aria-live="polite">{qty()}</div>
            <button
              type="button"
              class="qty-btn"
              aria-label="Tambah jumlah"
              disabled={qty() >= props.product.stock}
              onClick={() => setQty(qty() + 1)}
            >
              +
            </button>
          </div>
          <span class="pd-stock-label">
            {soldOut()
              ? "Stok habis"
              : props.product.stock <= 15
                ? `Tersisa ${props.product.stock}`
                : "Tersedia dalam stok"}
          </span>
        </div>
        <Show when={props.product.flash && qty() > props.product.flash.stock}>
          <p class="pd-stock-label" role="status">
            Harga flash sale hanya untuk {props.product.flash!.stock} barang. Dengan jumlah ini berlaku harga normal.
          </p>
        </Show>
      </div>

      <div class="pd-actions pd-actions-row">
        <button
          class="btn-buy pd-cart-btn"
          onClick={handleAddToCart}
          disabled={adding() || soldOut()}
        >
          <span class="material-symbols-outlined">
            {adding() ? "sync" : "shopping_cart"}
          </span>
          {soldOut() ? "Stok habis" : adding() ? "Menambahkan..." : "Keranjang"}
        </button>
        <button
          class="btn-buy pd-buy-btn"
          onClick={handleBuyNow}
          disabled={adding() || soldOut()}
        >
          <span class="material-symbols-outlined">bolt</span>
          Beli Sekarang
        </button>
        <button
          class="pd-wishlist-btn"
          classList={{ favorited: isFavorited() }}
          type="button"
          aria-label="Simpan ke wishlist"
          onClick={handleFavoriteClick}
          disabled={loadingFav()}
        >
          <span class="material-symbols-outlined">favorite</span>
        </button>
      </div>

      <div class="pd-contact-row">
        <a
          class="btn btn-wa"
          href={waUrl(`${props.product.waText}\n${props.product.name}\n${SITE_URL}/product/${props.product.slug}`)}
          target="_blank"
          rel="noopener noreferrer"
        >
          <MessageCircle size={18} aria-hidden="true" />
          {soldOut() ? "Tanya stok" : "Pesan lewat WhatsApp"}
        </a>
        <button type="button" class="btn btn-outline" onClick={handleShare}>
          <Share2 size={18} aria-hidden="true" />
          Bagikan
        </button>
      </div>

      {/* Favorite Folders Modal */}
      <Show when={showFavModal()}>
        <div class="pd-modal-overlay" onClick={() => setShowFavModal(false)}>
          <div
            class="pd-modal-content auth-card modern"
            onClick={(e) => e.stopPropagation()}
          >
            <button
              class="pd-modal-close"
              aria-label="Tutup"
              onClick={() => setShowFavModal(false)}
            >
              <span class="material-symbols-outlined">close</span>
            </button>

            <h3 class="pd-modal-title">Simpan ke Favorit</h3>
            <p class="pd-modal-subtitle">
              Pilih atau buat folder untuk menyimpan produk ini.
            </p>

            <div class="pd-modal-folder-list">
              <For each={userFolders()}>
                {(folder) => {
                  const active = productFolders().includes(folder);
                  return (
                    <button
                      onClick={() => toggleFolderFavorite(folder)}
                      class="pd-modal-folder-item"
                      classList={{ active }}
                    >
                      <div class="pd-modal-folder-meta">
                        <span class="material-symbols-outlined pd-modal-folder-icon">
                          folder
                        </span>
                        <span class="pd-modal-folder-name">{folder}</span>
                      </div>
                      <span class="material-symbols-outlined pd-modal-folder-check">
                        check_circle
                      </span>
                    </button>
                  );
                }}
              </For>
            </div>

            <form onSubmit={handleCreateFolder} class="pd-modal-form">
              <input
                type="text"
                placeholder="Folder baru..."
                aria-label="Nama folder baru"
                value={newFolderName()}
                onInput={(e) => setNewFolderName(e.currentTarget.value)}
                required
                class="pd-modal-input"
              />
              <button type="submit" class="pd-modal-submit-btn" aria-label="Buat folder">
                <span class="material-symbols-outlined">add</span>
              </button>
            </form>
          </div>
        </div>
      </Show>
    </div>
  );
};

// --- Main Page ---

export default function ProductDetail() {
  const params = useParams();
  const [result] = createResource(() => decodeSegment(params.id), fetchProductBySlug);

  return (
    <div class="min-h-screen bg-white">
      <Navbar />
      <Show
        when={result()?.product}
        keyed
        fallback={
          <main class="pd-container pd-missing">
            <Title>Produk Tidak Ditemukan | Aminah Jaya</Title>
            <HttpStatusCode code={result()?.failed ? 503 : 404} />
            <h1 class="pd-title">
              {result()?.failed ? "Produk belum bisa dimuat" : "Produk tidak ditemukan"}
            </h1>
            <p class="pd-desc">
              {result()?.failed
                ? "Server sedang bermasalah. Muat ulang halaman ini sebentar lagi."
                : "Produk ini sudah tidak dijual atau alamatnya salah."}
            </p>
            <A href="/shop" class="btn btn-primary">
              Buka katalog
            </A>
          </main>
        }
      >
        {(product) => <ProductView product={product} />}
      </Show>
      <Footer />
    </div>
  );
}

function ProductView(props: { product: Product }) {
  const [activeTab, setActiveTab] = createSignal("desc");
  const [showToast, setShowToast] = createSignal(false);
  const [toastMsg, setToastMsg] = createSignal("");
  const [colorOverrideImage, setColorOverrideImage] = createSignal<
    string | undefined
  >(undefined);

  const [catalog] = createResource(fetchCatalogProducts);
  /** Dari kategori yang sama dulu, lalu produk lain sampai terisi empat. */
  const related = () => {
    const others = (catalog() || []).filter((p) => p.id !== props.product.id && !isSoldOut(p));
    const same = (p: { category_name: string }) => p.category_name === props.product.categoryName;
    return [...others.filter(same), ...others.filter((p) => !same(p))].slice(0, 4);
  };

  let toastTimer: ReturnType<typeof setTimeout> | undefined;
  const triggerToast = (msg: string) => {
    clearTimeout(toastTimer);
    setToastMsg(msg);
    setShowToast(true);
    toastTimer = setTimeout(() => setShowToast(false), 3000);
  };
  onCleanup(() => clearTimeout(toastTimer));

  let mainRef: HTMLElement | undefined;

  onMount(() => {
    void loadFavoriteIds();
    if (!mainRef || window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;

    // Hanya bagian di bawah lipatan: isi paling atas sudah tampil dari server.
    const motion = gsap.context(() => {
      mainRef!.querySelectorAll(".pd-section:not(.pd-section-hero)").forEach((section) => {
        const story = section.classList.contains("story-block");
        gsap.fromTo(
          story ? section.querySelectorAll(".story-content > *, .story-picture") : section,
          { opacity: 0, y: 40 },
          {
            opacity: 1,
            y: 0,
            duration: 1,
            stagger: story ? 0.15 : 0,
            ease: "power3.out",
            scrollTrigger: { trigger: section, start: "top 85%", toggleActions: "play none none none" },
            clearProps: "all",
          },
        );
      });
    }, mainRef);
    onCleanup(() => motion.revert());
  });

  createEffect(
    on(
      activeTab,
      () => {
        const panels = mainRef?.querySelectorAll(".tab-content > div");
        if (panels?.length && !window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
          gsap.fromTo(
            panels,
            { opacity: 0, y: 15 },
            { opacity: 1, y: 0, duration: 0.4, ease: "power2.out", clearProps: "all" },
          );
        }
      },
      { defer: true },
    ),
  );

  const config = () => getCategoryConfig(props.product.category);
  const summary = () =>
    (props.product.subtitle || props.product.desc || `Beli ${props.product.name} di Aminah Jaya.`)
      .replace(/\s+/g, " ")
      .slice(0, 160);

  return (
    <>
      <Title>{`${props.product.name} | Aminah Jaya`}</Title>
      <Meta name="description" content={summary()} />
      <Meta property="og:type" content="product" />
      <Meta property="og:title" content={props.product.name} />
      <Meta property="og:description" content={summary()} />
      <Meta property="og:url" content={`${SITE_URL}/product/${props.product.slug}`} />
      <Show when={props.product.images[0]}>
        <Meta property="og:image" content={props.product.images[0]} />
      </Show>

        <main ref={mainRef}>
          <Breadcrumb name={props.product.name} />

          {/* Hero: Gallery + Info */}
          <section class="pd-section pd-section-hero">
            <div class="pd-container">
              <div class="pd-hero-grid">
                <Gallery
                  images={props.product.images}
                  certs={props.product.certifications}
                  id={props.product.id}
                  name={props.product.name}
                  forcedImage={colorOverrideImage}
                />
                <ProductInfo
                  product={props.product}
                  onAction={triggerToast}
                  onColorChange={setColorOverrideImage}
                />
              </div>

              {/* Tabs */}
              <div class="tabs">
                <div class="tab-head">
                  <button
                    class={`tab-btn ${activeTab() === "desc" ? "active" : ""}`}
                    onClick={() => setActiveTab("desc")}
                  >
                    Deskripsi
                  </button>

                  <Show when={props.product.ingredients.length > 0}>
                    <button
                      class={`tab-btn ${activeTab() === "ingred" ? "active" : ""}`}
                      onClick={() => setActiveTab("ingred")}
                    >
                      {config().ingredientLabel}
                    </button>
                  </Show>

                  <Show when={props.product.howToUse.length > 0}>
                    <button
                      class={`tab-btn ${activeTab() === "how" ? "active" : ""}`}
                      onClick={() => setActiveTab("how")}
                    >
                      {config().howToLabel}
                    </button>
                  </Show>
                </div>

                <div class="tab-content">
                  <Show when={activeTab() === "desc"}>
                    <div class="pd-desc pd-desc-limited">
                      <p class="pd-desc-text">{props.product.desc || "Belum ada deskripsi untuk produk ini."}</p>
                    </div>
                  </Show>

                  <Show when={activeTab() === "ingred"}>
                    <div class="spec-list">
                      <For each={props.product.ingredients}>
                        {(item) => (
                          <div class="spec-item spec-item-sand">
                            <div class="spec-icon spec-icon-white">
                              {config().ingredientIcon}
                            </div>
                            <div>
                              <div class="spec-item-title">{item.name}</div>
                              <div class="spec-item-desc">{item.desc}</div>
                            </div>
                          </div>
                        )}
                      </For>
                    </div>
                  </Show>

                  <Show when={activeTab() === "how"}>
                    <div class="spec-list">
                      <For each={props.product.howToUse}>
                        {(item) => (
                          <div class="spec-item spec-item-centered">
                            <div class="spec-icon spec-icon-step">
                              {item.num}
                            </div>
                            <div class="spec-step-text">{item.text}</div>
                          </div>
                        )}
                      </For>
                    </div>
                  </Show>
                </div>
              </div>
            </div>
          </section>

          {/* Story Block */}
          <Show when={props.product.story.image}>
            <section class="story-block pd-section">
              <div class="pd-container">
                <div class="story-grid">
                  <div class="story-content">
                    <h2
                      class="pd-title"
                      innerHTML={applyReplaces(
                        props.product.story.heading,
                        config().storyHeadingReplace,
                      )}
                    />
                    <p class="story-subheading">{props.product.story.subheading}</p>
                  </div>
                  <picture class="story-picture">
                    <Show when={props.product.story.image_mobile}>
                      <source
                        media="(max-width: 768px)"
                        srcset={props.product.story.image_mobile}
                      />
                    </Show>
                    <img
                      class="story-img"
                      src={props.product.story.image}
                      alt=""
                    />
                  </picture>
                </div>
              </div>
            </section>
          </Show>

          {/* Macro Detail Block */}
          <Show when={props.product.macro.image || props.product.macro.title}>
            <section class="pd-section">
              <div class="pd-container">
                <div class="macro-grid">
                  <Show when={props.product.macro.image}>
                    <div class="macro-img-wrap">
                      <img
                        src={props.product.macro.image}
                        alt=""
                        class="macro-img-inner"
                      />
                    </div>
                  </Show>
                  <div>
                    <span class="pd-label">{config().macroLabel}</span>
                    <h2
                      class="pd-title"
                      innerHTML={applyReplaces(
                        props.product.macro.title,
                        config().macroTitleReplace,
                      )}
                    />
                    <p class="pd-desc pd-desc-margin">
                      {props.product.macro.desc}
                    </p>
                    <Show when={props.product.macro.specs.length > 0}>
                      <div class="spec-list">
                        <For each={props.product.macro.specs}>
                          {(spec) => (
                            <div class="spec-item">
                              <div class="spec-icon">{spec.icon}</div>
                              <div>
                                <div class="macro-spec-name">{spec.name}</div>
                                <div class="macro-spec-desc">{spec.desc}</div>
                              </div>
                            </div>
                          )}
                        </For>
                      </div>
                    </Show>
                  </div>
                </div>
              </div>
            </section>
          </Show>

          {/* Benefits Grid */}
          <Show when={props.product.benefits.length > 0}>
            <section class="pd-section pd-section-benefits">
              <div class="pd-container">
                <div class="pd-benefits-header">
                  <span class="pd-benefits-label">Keunggulan & Manfaat</span>
                  <h2 class="pd-title">Manfaat Produk Ini</h2>
                </div>
                <div class="feat-grid">
                  <For each={props.product.benefits}>
                    {(item) => (
                      <div class="feat-card">
                        <div class="feat-icon">{item.icon}</div>
                        <div class="feat-name">{item.name}</div>
                      </div>
                    )}
                  </For>
                </div>
              </div>
            </section>
          </Show>

          {/* Dynamic Table: Dosage / Size Chart */}
          <Show when={props.product.dosage.length > 0}>
            <section class="pd-section">
              <div class="pd-container">
                <h2 class="pd-title">{config().tableTitle}</h2>
                <p class="pd-desc">{config().tableDesc}</p>
                <div class="size-table-wrap">
                  <table class="size-table">
                    <thead>
                      <tr>
                        <For each={config().tableHeaders}>
                          {(h) => <th>{h}</th>}
                        </For>
                      </tr>
                    </thead>
                    <tbody>
                      <For each={props.product.dosage}>
                        {(row) => (
                          <tr>
                            <td>
                              <strong>{row.goal}</strong>
                            </td>
                            <td>{row.dose}</td>
                            <td>{row.duration}</td>
                            <td>{row.time}</td>
                          </tr>
                        )}
                      </For>
                    </tbody>
                  </table>
                </div>
              </div>
            </section>
          </Show>

          {/* Related Products */}
          <Show when={related().length > 0}>
            <section class="pd-section">
              <div class="pd-container">
                <h2 class="pd-title pd-title-related">Produk Lainnya</h2>
                <div class="hm-product-grid">
                  <For each={related()}>{(item) => <ProductCard product={item} />}</For>
                </div>
              </div>
            </section>
          </Show>
        </main>

      {/* Toast */}
      <div class={`toast ${showToast() ? "show" : ""}`} role="status">
        <div class="toast-inner">
          <span class="material-symbols-outlined" aria-hidden="true">info</span>
          {toastMsg()}
        </div>
      </div>
    </>
  );
}
