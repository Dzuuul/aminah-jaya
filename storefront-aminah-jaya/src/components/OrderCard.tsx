import { For, Show, createSignal } from "solid-js";
import { A, useNavigate } from "@solidjs/router";
import {
  addToCart,
  cancelOrder,
  confirmOrderReceived,
  formatCurrency,
  getOrderTracking,
  type CustomerOrder,
} from "~/lib/api";
import { refetchCartCount } from "~/lib/cart-store";
import {
  awaitsPayment,
  courierLabel,
  isPaid,
  orderDateTime,
  orderHelpUrl,
  orderStatusLabel,
  paymentMethodLabel,
  recipientOf,
  savedPaymentUrl,
} from "~/lib/orders";

type TrackingStep = { note?: string; status?: string; updated_at?: string };

export default function OrderCard(props: {
  order: CustomerOrder;
  open?: boolean;
  onChanged: () => unknown;
}) {
  const navigate = useNavigate();
  const order = () => props.order;
  const recipient = () => recipientOf(order());

  const [busy, setBusy] = createSignal(false);
  const [error, setError] = createSignal("");
  const [tracking, setTracking] = createSignal<TrackingStep[] | null>(null);
  const [copied, setCopied] = createSignal(false);

  const run = async (action: () => Promise<unknown>) => {
    if (busy()) return;
    setBusy(true);
    setError("");
    try {
      await action();
    } catch (e) {
      setError(e instanceof Error ? e.message : "Permintaan gagal. Coba lagi.");
    } finally {
      setBusy(false);
    }
  };

  const handleCancel = () => {
    if (!confirm(`Batalkan pesanan ${order().order_number}? Pesanan yang dibatalkan tidak bisa diaktifkan lagi.`)) return;
    void run(async () => {
      await cancelOrder(order().id);
      await props.onChanged();
    });
  };

  const handleReceived = () => {
    if (!confirm("Paketnya sudah Anda terima? Pesanan akan ditandai selesai.")) return;
    void run(async () => {
      await confirmOrderReceived(order().id);
      await props.onChanged();
    });
  };

  const handleTrack = () =>
    run(async () => {
      try {
        const data = await getOrderTracking(order().id);
        const history = data?.history || data?.courier?.history || [];
        setTracking(Array.isArray(history) ? [...history].reverse() : []);
      } catch {
        // Riwayat dari kurir hanya pelengkap: nomor resinya tetap tampil.
        setTracking([]);
      }
    });

  const handleBuyAgain = () =>
    run(async () => {
      const failed: string[] = [];
      let added = 0;
      for (const item of order().items) {
        try {
          if (!item.product_slug) throw new Error("sudah tidak dijual");
          await addToCart(item.product_id, item.quantity, item.variant_label || undefined);
          added += 1;
        } catch (e) {
          failed.push(`${item.product_name} (${e instanceof Error ? e.message : "gagal"})`);
        }
      }
      await refetchCartCount();
      if (failed.length > 0) {
        throw new Error(
          `${added > 0 ? "Sebagian barang sudah masuk keranjang. " : ""}Tidak bisa ditambahkan: ${failed.join("; ")}`,
        );
      }
      navigate("/cart");
    });

  const copyTracking = async () => {
    try {
      await navigator.clipboard.writeText(order().tracking_number!);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      setError("Nomor resi tidak bisa disalin di browser ini.");
    }
  };

  return (
    <article class="profile-order-card" id={`pesanan-${order().order_number}`}>
      <div class="profile-order-header">
        <div>
          <div class="profile-order-num">#{order().order_number}</div>
          <div class="profile-order-date">{orderDateTime(order().ordered_at)}</div>
        </div>
        <span class={`profile-order-badge ${order().status}`}>{orderStatusLabel(order())}</span>
      </div>

      <ul class="order-items">
        <For each={order().items}>
          {(item) => (
            <li class="order-item">
              <img src={item.product_thumbnail || "/home/logo.webp"} alt="" loading="lazy" width="56" height="56" />
              <div class="order-item__info">
                <Show when={item.product_slug} fallback={<span>{item.product_name}</span>}>
                  <A href={`/product/${item.product_slug}`}>{item.product_name}</A>
                </Show>
                <span class="order-item__meta">
                  {item.quantity} × {formatCurrency(item.unit_price)}
                  {item.variant_label ? ` · ${item.variant_label}` : ""}
                </span>
              </div>
              <span class="profile-order-item-price">{formatCurrency(item.subtotal)}</span>
            </li>
          )}
        </For>
      </ul>

      <Show when={order().tracking_number}>
        <div class="order-tracking">
          <div>
            <span class="order-item__meta">Nomor resi {courierLabel(order())}</span>
            <strong>{order().tracking_number}</strong>
          </div>
          <button type="button" class="profile-btn-secondary" onClick={copyTracking}>
            {copied() ? "Tersalin" : "Salin"}
          </button>
          <button type="button" class="profile-btn-secondary" onClick={handleTrack} disabled={busy()}>
            Lacak paket
          </button>
        </div>
      </Show>
      <Show when={tracking()}>
        {(steps) => (
          <Show
            when={steps().length > 0}
            fallback={
              <p class="order-note" role="status">
                Riwayat perjalanan belum tersedia di sini. Pakai nomor resi di atas di situs kurirnya.
              </p>
            }
          >
            <ol class="order-steps">
              <For each={steps()}>
                {(step) => (
                  <li>
                    <span>{step.note || step.status}</span>
                    <Show when={step.updated_at}>
                      <time datetime={step.updated_at}>{orderDateTime(step.updated_at!)}</time>
                    </Show>
                  </li>
                )}
              </For>
            </ol>
          </Show>
        )}
      </Show>

      <details class="order-details" open={props.open}>
        <summary>Rincian pesanan</summary>
        <dl>
          <div>
            <dt>Dikirim ke</dt>
            <dd>
              <Show when={recipient().name}>
                <strong>{recipient().name}</strong> ({recipient().phone})
                <br />
              </Show>
              {recipient().street}
              <Show when={recipient().region}>
                <br />
                {recipient().region}
              </Show>
            </dd>
          </div>
          <div>
            <dt>Kurir</dt>
            <dd>{courierLabel(order()) || "Ditentukan toko"}</dd>
          </div>
          <div>
            <dt>Pembayaran</dt>
            <dd>
              {paymentMethodLabel(order().payment_method)}
              {isPaid(order()) ? ", sudah dibayar" : ""}
            </dd>
          </div>
          <Show when={order().notes}>
            <div>
              <dt>Catatan</dt>
              <dd>{order().notes}</dd>
            </div>
          </Show>
          <div>
            <dt>Total barang</dt>
            <dd>{formatCurrency(order().total_amount)}</dd>
          </div>
          <div>
            <dt>Ongkos kirim</dt>
            <dd>{formatCurrency(order().shipping_cost)}</dd>
          </div>
          <Show when={order().discount_amount > 0}>
            <div>
              <dt>Diskon{order().coupon_code ? ` (${order().coupon_code})` : ""}</dt>
              <dd>-{formatCurrency(order().discount_amount)}</dd>
            </div>
          </Show>
        </dl>
      </details>

      <Show when={error()}>
        <p class="cart-item-problem" role="alert">{error()}</p>
      </Show>

      <div class="profile-order-footer">
        <div>
          <span class="profile-order-total-label">Total Pembayaran</span>
          <div class="profile-order-total-price">{formatCurrency(order().grand_total)}</div>
        </div>
        <div class="order-actions">
          <Show when={order().can_cancel}>
            <button type="button" class="profile-btn-secondary" onClick={handleCancel} disabled={busy()}>
              Batalkan
            </button>
          </Show>
          <Show when={awaitsPayment(order())}>
            <Show
              when={savedPaymentUrl(order().order_number)}
              fallback={
                <a
                  class="profile-btn-primary"
                  href={orderHelpUrl(order().order_number, "saya ingin membayar")}
                  target="_blank"
                  rel="noopener noreferrer"
                >
                  Bayar lewat WhatsApp
                </a>
              }
            >
              {(url) => (
                <a class="profile-btn-primary" href={url()}>
                  Bayar sekarang
                </a>
              )}
            </Show>
          </Show>
          <Show when={order().status === "shipped"}>
            <button type="button" class="profile-btn-primary" onClick={handleReceived} disabled={busy()}>
              Pesanan diterima
            </button>
          </Show>
          <Show when={["delivered", "cancelled", "refunded"].includes(order().status)}>
            <button type="button" class="profile-btn-primary" onClick={handleBuyAgain} disabled={busy()}>
              Beli lagi
            </button>
          </Show>
          <Show when={!awaitsPayment(order())}>
            <a
              class="profile-btn-secondary"
              href={orderHelpUrl(order().order_number, "saya butuh bantuan")}
              target="_blank"
              rel="noopener noreferrer"
            >
              Bantuan
            </a>
          </Show>
        </div>
      </div>
    </article>
  );
}
