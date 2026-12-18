import { createSignal } from "solid-js";
import { refetchCartCount } from "./cart-store";

export interface CustomerProfile {
  id: string;
  name: string;
  email: string;
  phone?: string;
  created_at: string;
}

const [showLoginModal, setShowLoginModal] = createSignal(false);
const [customerProfile, setCustomerProfile] = createSignal<CustomerProfile | null>(null);

export { showLoginModal, setShowLoginModal, customerProfile, setCustomerProfile };

/** Simpan sesi setelah login berhasil dan muat keranjang milik akun itu. */
export const startSession = async (data: { token: string; user: CustomerProfile }) => {
  localStorage.setItem("customer_token", data.token);
  localStorage.setItem("customer_profile", JSON.stringify(data.user));
  setCustomerProfile(data.user);
  setShowLoginModal(false);
  await refetchCartCount();
};

export const endSession = () => {
  localStorage.removeItem("customer_token");
  localStorage.removeItem("customer_profile");
  setCustomerProfile(null);
  void refetchCartCount();
};

/** Tujuan setelah login. Hanya path di situs ini, supaya tautan login tidak bisa mengarah ke situs lain. */
export const safeRedirect = (value: string | string[] | undefined) => {
  const path = Array.isArray(value) ? value[0] : value;
  if (!path || !path.startsWith("/")) return "/profile";
  try {
    const url = new URL(path, "https://aminahjaya.invalid");
    return url.host === "aminahjaya.invalid" ? url.pathname + url.search + url.hash : "/profile";
  } catch {
    return "/profile";
  }
};

export const MIN_PASSWORD_LENGTH = 8;
