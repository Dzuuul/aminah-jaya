import type { CustomerOrder } from "./api";
import { waUrl } from "./store-info";

const STATUS_LABELS: Record<string, string> = {
  pending: "Menunggu konfirmasi",
  confirmed: "Dikonfirmasi",
  processing: "Dikemas",
  shipped: "Dikirim",
  delivered: "Selesai",
  cancelled: "Dibatalkan",
  refunded: "Dana dikembalikan",
};

const PAYMENT_METHODS: Record<string, string> = {
  cod: "Bayar di tempat (COD)",
  transfer: "Transfer bank",
  qris: "QRIS / dompet digital",
  other: "Pembayaran online",
};

type OrderState = Pick<CustomerOrder, "status" | "payment_status" | "payment_method">;

export const isPaid = (o: OrderState) => o.payment_status === "paid";

/** COD dibayar ke kurir; pesanan lain harus dibayar dulu sebelum dikemas. */
export const awaitsPayment = (o: OrderState) =>
  o.payment_method !== "cod" &&
  ["pending", "confirmed"].includes(o.status) &&
  ["unpaid", "pending", "failed"].includes(o.payment_status);

export const orderStatusLabel = (o: OrderState) => {
  if (awaitsPayment(o)) return o.payment_status === "failed" ? "Pembayaran gagal" : "Menunggu pembayaran";
  if (o.status === "pending" && isPaid(o)) return "Dibayar";
  return STATUS_LABELS[o.status] || o.status;
};

export const paymentMethodLabel = (method: string | null) =>
  PAYMENT_METHODS[method || ""] || "Pembayaran online";

/** Checkout menyimpan penerima sebagai "nama | nomor HP | alamat". */
export const recipientOf = (order: CustomerOrder) => {
  const parts = (order.shipping_address || "").split(" | ");
  const [name, phone, street] =
    parts.length >= 3 ? [parts[0], parts[1], parts.slice(2).join(" | ")] : ["", "", order.shipping_address || ""];
  const region = [order.shipping_city, order.shipping_province, order.shipping_postal_code].filter(Boolean);
  return { name, phone, street, region: region.join(", ") };
};

export const courierLabel = (order: CustomerOrder) =>
  [order.courier?.toUpperCase(), order.courier_service?.toUpperCase()].filter(Boolean).join(" ");

const PAYMENT_PAGE_TTL_MS = 60 * 60 * 1000;

/** Halaman bayar Duitku yang dibuat saat checkout di perangkat ini, selama masih berlaku. */
export const savedPaymentUrl = (orderNumber: string): string | null => {
  try {
    const saved = JSON.parse(localStorage.getItem(`duitku_payment_${orderNumber}`) || "null");
    const fresh = saved?.savedAt && Date.now() - saved.savedAt < PAYMENT_PAGE_TTL_MS;
    return fresh && saved.paymentUrl ? saved.paymentUrl : null;
  } catch {
    return null;
  }
};

export const orderHelpUrl = (orderNumber: string, topic: string) =>
  waUrl(`Halo Aminah Jaya, ${topic} untuk pesanan ${orderNumber}.`);

export const orderDateTime = (iso: string) =>
  new Intl.DateTimeFormat("id-ID", { dateStyle: "medium", timeStyle: "short" }).format(new Date(iso));
