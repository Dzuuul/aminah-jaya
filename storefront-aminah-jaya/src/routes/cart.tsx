import { createSignal, createResource, createMemo, onMount, For, Show } from "solid-js";
import { Title } from "@solidjs/meta";
import { A } from "@solidjs/router";
import { getCart, updateCartItem, removeFromCart, formatCurrency, isUnauthorized } from "~/lib/api";
import { customerProfile, endSession, setShowLoginModal } from "~/lib/auth-store";
import { canAddOne, cartItemProblem, refetchCartCount } from "~/lib/cart-store";
import Navbar from "~/components/Navbar";
import Footer from "~/components/Footer";
import Loading from "~/components/ui/Loading";

export default function Cart() {
  // Token hanya ada di browser, jadi server dan render pertama menampilkan "memuat".
  const [mounted, setMounted] = createSignal(false);
  onMount(() => setMounted(true));
  const isGuest = () => !customerProfile() && !localStorage.getItem("customer_token");

  // Ikut profil, supaya keranjang langsung terisi setelah login dari modal di halaman ini.
  const [cartItems, { refetch }] = createResource(
    () => mounted() && { account: customerProfile()?.id },
    async () => {
      if (isGuest()) return [];
      try {
        return await getCart();
      } catch (e) {
        if (isUnauthorized(e)) {
          endSession();
          return [];
        }
        throw e;
      }
    },
  );
  const [error, setError] = createSignal("");
  const isLoading = () => cartItems.state === "unresolved" || cartItems.state === "pending";
  const items = () => (cartItems.error ? [] : cartItems() || []);
  const hasProblem = createMemo(() => items().some((item) => cartItemProblem(item, items())));
  const [updating, setUpdating] = createSignal<string | null>(null);

  const subtotal = () => items().reduce((acc, item) => acc + item.product_price * item.quantity, 0);

  /** Harga dan stok dihitung ulang API (flash sale, stok), jadi keranjang selalu dimuat ulang. */
  const change = async (id: string, action: () => Promise<unknown>) => {
    setUpdating(id);
    setError("");
    try {
      await action();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Keranjang gagal diperbarui. Coba lagi.");
    } finally {
      await Promise.all([refetch(), refetchCartCount()]);
      setUpdating(null);
    }
  };

  const handleUpdateQty = (id: string, newQty: number) => {
    if (newQty >= 1) void change(id, () => updateCartItem(id, newQty));
  };

  const handleRemove = (id: string) => {
    if (confirm("Hapus item ini dari keranjang?")) void change(id, () => removeFromCart(id));
  };

  return (
    <div class="min-h-screen bg-[#fcfcfc]">
      <Title>Keranjang Belanja | Aminah Jaya</Title>
      <Navbar />
      <main class="cart-page-container">
        <div class="cart-content">
          <div class="cart-header-main">
            <h1 class="cart-title-main">Keranjang Belanja</h1>
            <p class="cart-subtitle-main">Kelola produk pilihan Anda sebelum melakukan pembayaran</p>
          </div>

          <Show when={!isLoading()} fallback={<div class="py-20"><Loading message="Memuat keranjang..." /></div>}>
            <Show when={error()}>
              <div class="error-message" role="alert">{error()}</div>
            </Show>
            <Show when={items().length > 0} fallback={
              <div class="empty-cart">
                <div class="empty-cart-icon">🛒</div>
                <Show
                  when={!cartItems.error}
                  fallback={
                    <>
                      <h2>Keranjang belum bisa dimuat</h2>
                      <p>{(cartItems.error as Error)?.message}</p>
                      <button type="button" class="btn-shop-now" onClick={() => refetch()}>Coba lagi</button>
                    </>
                  }
                >
                  <Show
                    when={!isGuest()}
                    fallback={
                      <>
                        <h2>Masuk untuk melihat keranjang</h2>
                        <p>Keranjang belanja tersimpan di akun Anda, jadi bisa dibuka dari perangkat mana pun.</p>
                        <button type="button" class="btn-shop-now" onClick={() => setShowLoginModal(true)}>Masuk</button>
                      </>
                    }
                  >
                    <h2>Keranjang Anda Kosong</h2>
                    <p>Sepertinya Anda belum menambahkan produk apapun ke keranjang.</p>
                    <A href="/shop" class="btn-shop-now">Mulai Belanja</A>
                  </Show>
                </Show>
              </div>
            }>
              <div class="cart-grid-main">
                <div class="cart-items-list">
                  <For each={items()}>
                    {(item) => (
                      <div class="cart-item-card">
                        <div class="cart-item-img">
                          <img src={item.product_thumbnail || "/home/logo.webp"} alt={item.product_name} />
                        </div>
                        <div class="cart-item-details">
                          <A href={`/product/${item.product_slug}`} class="cart-item-name">{item.product_name}</A>
                          <Show when={item.variant_label}>
                            <div class="cart-item-variant">Varian: {item.variant_label}</div>
                          </Show>
                          <div class="cart-item-price">
                            {formatCurrency(item.product_price)}
                            <Show when={item.product_price < item.product_regular_price}>
                              {" "}<s class="cart-item-old-price">{formatCurrency(item.product_regular_price)}</s>
                            </Show>
                          </div>
                          <Show when={cartItemProblem(item, items())}>
                            {(problem) => <p class="cart-item-problem" role="alert">{problem()}</p>}
                          </Show>
                          <div class="cart-item-actions-row">
                            <div class="cart-qty-ctrl">
                              <button 
                                type="button"
                                class="qty-btn-sm"
                                aria-label={`Kurangi jumlah ${item.product_name}`}
                                onClick={() => handleUpdateQty(item.id, item.quantity - 1)}
                                disabled={updating() === item.id || item.quantity <= 1}
                              >−</button>
                              <span class="qty-val">{item.quantity}</span>
                              <button 
                                type="button"
                                class="qty-btn-sm"
                                aria-label={`Tambah jumlah ${item.product_name}`}
                                onClick={() => handleUpdateQty(item.id, item.quantity + 1)}
                                disabled={updating() === item.id || !canAddOne(item, items())}
                              >+</button>
                            </div>
                            <button 
                              class="btn-remove-item" 
                              onClick={() => handleRemove(item.id)}
                              disabled={updating() === item.id}
                            >
                              <span class="material-symbols-outlined">delete</span>
                              Hapus
                            </button>
                          </div>
                        </div>
                        <div class="cart-item-total">
                          {formatCurrency(item.product_price * item.quantity)}
                        </div>
                      </div>
                    )}
                  </For>
                </div>

                <div class="cart-summary-sidebar">
                  <div class="summary-card">
                    <h3 class="summary-title">Ringkasan Belanja</h3>
                    <div class="summary-row">
                      <span>Total Harga ({items().reduce((sum, item) => sum + item.quantity, 0)} barang)</span>
                      <span>{formatCurrency(subtotal())}</span>
                    </div>
                    <div class="summary-divider"></div>
                    <div class="summary-row total">
                      <span>Subtotal</span>
                      <span class="total-price">{formatCurrency(subtotal())}</span>
                    </div>
                    <Show
                      when={!hasProblem()}
                      fallback={<p class="checkout-note" role="status">Perbaiki barang yang ditandai sebelum checkout.</p>}
                    >
                      <A href="/checkout" class="btn-checkout-main" style={{ "text-decoration": "none", "display": "flex", "align-items": "center", "justify-content": "center", "gap": "8px", "color": "white" }}>
                        Lanjut ke Checkout
                        <span class="material-symbols-outlined" aria-hidden="true">arrow_forward</span>
                      </A>
                      <p class="checkout-note">Ongkir dan voucher dihitung di halaman checkout</p>
                    </Show>
                  </div>
                </div>
              </div>
            </Show>
          </Show>
        </div>
      </main>
      <Footer />
    </div>
  );
}
