import { createSignal } from "solid-js";
import { getCart, CartItem } from "./api";

const [cartCount, setCartCount] = createSignal(0);
const [cartItems, setCartItems] = createSignal<CartItem[]>([]);
const [cartLoading, setCartLoading] = createSignal(false);

export const refetchCartCount = async () => {
  if (typeof window === "undefined") return;
  const token = localStorage.getItem("customer_token");
  if (!token) {
    setCartCount(0);
    setCartItems([]);
    return;
  }
  setCartLoading(true);
  try {
    const items = await getCart();
    setCartCount(items.length);
    setCartItems(items);
  } catch (e) {
    setCartCount(0);
    setCartItems([]);
  } finally {
    setCartLoading(false);
  }
};

export { cartCount, setCartCount, cartItems, setCartItems, cartLoading };

/** Alasan barang ini belum bisa di-checkout, atau null bila tidak ada masalah. */
export const cartItemProblem = (item: CartItem, items: CartItem[]) => {
  if (!item.product_available) return "Sudah tidak dijual. Hapus dari keranjang.";
  if (item.product_stock <= 0) return "Stok habis. Hapus dari keranjang.";
  // Semua varian satu produk memakai stok yang sama.
  const wanted = items
    .filter((other) => other.product_id === item.product_id)
    .reduce((sum, other) => sum + other.quantity, 0);
  return wanted > item.product_stock ? `Stok tinggal ${item.product_stock}. Kurangi jumlahnya.` : null;
};

/** Masih boleh ditambah satu lagi? */
export const canAddOne = (item: CartItem, items: CartItem[]) =>
  items
    .filter((other) => other.product_id === item.product_id)
    .reduce((sum, other) => sum + other.quantity, 0) < item.product_stock;
