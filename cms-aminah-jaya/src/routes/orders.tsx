import { createResource, createSignal, Show, For } from "solid-js";
import { Eye, Loader2 } from "lucide-solid";
import Layout from "../components/Layout";
import DataTable, { Column, FilterDef } from "../components/DataTable";
import Modal from "../components/Modal";
import ConfirmModal from "../components/ConfirmModal";
import { toast } from "../lib/toast";
import { getOrders, getOrder, Order, formatCurrency, updateOrderStatus, markOrderPaid } from "../lib/api";

/** The values `orders.status` accepts (api-cms `update_order_status`), in workflow order. */
const ORDER_STATUSES = [
  { value: "pending", label: "Menunggu" },
  { value: "confirmed", label: "Dikonfirmasi" },
  { value: "processing", label: "Diproses" },
  { value: "shipped", label: "Dikirim" },
  { value: "delivered", label: "Diterima" },
  { value: "cancelled", label: "Dibatalkan" },
  { value: "refunded", label: "Dikembalikan" },
];

/** `orders.payment_status`, set by the Duitku webhook or by "Tandai Dibayar". */
const PAYMENT_STATUSES = [
  { value: "paid", label: "Lunas" },
  { value: "unpaid", label: "Belum dibayar" },
  { value: "pending", label: "Menunggu pembayaran" },
  { value: "failed", label: "Gagal" },
  { value: "refunded", label: "Dana dikembalikan" },
];

const statusBadge = (order: Pick<Order, "status" | "payment_status">) => {
  if (order.status === "pending" && order.payment_status === "failed") return { text: "Gagal", color: "badge-red" };
  const label = ORDER_STATUSES.find((s) => s.value === order.status)?.label ?? order.status;
  switch (order.status) {
    case "pending": return { text: label, color: "badge-orange" };
    case "delivered": return { text: label, color: "badge-green" };
    case "cancelled": return { text: label, color: "badge-red" };
    case "refunded": return { text: label, color: "badge-gray" };
    default: return { text: label, color: "badge-blue" };
  }
};

const paymentBadge = (paymentStatus: string) => {
  const text = PAYMENT_STATUSES.find((s) => s.value === paymentStatus)?.label ?? paymentStatus;
  switch (paymentStatus) {
    case "paid": return { text, color: "badge-green" };
    case "failed": return { text, color: "badge-red" };
    case "refunded": return { text, color: "badge-gray" };
    default: return { text, color: "badge-orange" };
  }
};

/** Same rule as api-cms `mark_order_paid`. */
const canMarkPaid = (order: Pick<Order, "status" | "payment_status">) =>
  !["paid", "refunded"].includes(order.payment_status) && !["cancelled", "refunded"].includes(order.status);

export default function Orders() {
  // Pagination states
  const [currentPage, setCurrentPage] = createSignal(1);
  const [itemsPerPage, setItemsPerPage] = createSignal(10);

  // createResource automatically refetches when the source (first argument function) returns a new value.
  const [orders, { refetch }] = createResource(
    () => ({ page: currentPage(), limit: itemsPerPage() }),
    ({ page, limit }) => getOrders(page, limit)
  );
  
  // Modal state
  const [selectedOrder, setSelectedOrder] = createSignal<Order | null>(null);
  const [isModalOpen, setIsModalOpen] = createSignal(false);
  const [isUpdating, setIsUpdating] = createSignal(false);
  const [isLoadingDetail, setIsLoadingDetail] = createSignal(false);
  const [confirmPaid, setConfirmPaid] = createSignal(false);

  const handleViewOrder = async (order: Order) => {
    setSelectedOrder(order);
    setIsModalOpen(true);
    setIsLoadingDetail(true);
    try {
      const detail = await getOrder(order.id);
      setSelectedOrder(detail);
    } catch (err: any) {
      toast.error(err.message || "Gagal memuat rincian pesanan");
    } finally {
      setIsLoadingDetail(false);
    }
  };

  const handleStatusChange = async (newStatus: string) => {
    const order = selectedOrder();
    if (!order) return;

    setIsUpdating(true);
    try {
      await updateOrderStatus(order.id, newStatus);
      toast.success(`Status pesanan ${order.order_number} berhasil diperbarui`);
      refetch();
      // Update local state to reflect change immediately in modal
      setSelectedOrder(prev => prev ? { ...prev, status: newStatus } : null);
    } catch (err: any) {
      toast.error(err.message || "Gagal memperbarui status pesanan");
    } finally {
      setIsUpdating(false);
    }
  };

  const handleSaveTracking = async (e: SubmitEvent) => {
    e.preventDefault();
    const order = selectedOrder();
    if (!order) return;
    const form = new FormData(e.currentTarget as HTMLFormElement);
    const tracking_number = String(form.get("tracking_number") ?? "").trim();
    const courier = String(form.get("courier") ?? "").trim();
    if (!tracking_number) {
      toast.error("Isi nomor resi terlebih dahulu");
      return;
    }
    // A parcel with a receipt number is on its way, so an order still being packed moves on too.
    const status = ["pending", "confirmed", "processing"].includes(order.status) ? "shipped" : order.status;
    setIsUpdating(true);
    try {
      await updateOrderStatus(order.id, status, { tracking_number, courier });
      toast.success(`Resi ${order.order_number} tersimpan`);
      refetch();
      setSelectedOrder(await getOrder(order.id));
    } catch (err: any) {
      toast.error(err.message || "Gagal menyimpan resi");
    } finally {
      setIsUpdating(false);
    }
  };

  const handleMarkPaid = async () => {
    const order = selectedOrder();
    if (!order) return;
    setIsUpdating(true);
    try {
      await markOrderPaid(order.id);
      toast.success(`Pesanan ${order.order_number} ditandai lunas`);
      refetch();
      setSelectedOrder(await getOrder(order.id));
    } catch (err: any) {
      toast.error(err.message || "Gagal menandai pesanan lunas");
    } finally {
      setIsUpdating(false);
    }
  };

  const columns: Column<Order>[] = [
    {
      header: "Nomor Pesanan",
      accessor: "order_number",
      render: (item) => <span style={{ "font-weight": "700", color: "var(--color-ink)" }}>{item.order_number}</span>
    },
    {
      header: "Tanggal",
      accessor: "ordered_at",
      render: (item) => {
        const d = new Date(item.ordered_at);
        return <span style={{ color: "var(--color-ink-light)", "white-space": "nowrap" }}>{d.toLocaleDateString('id-ID')} {d.toLocaleTimeString('id-ID', { hour: '2-digit', minute: '2-digit' })}</span>
      }
    },
    {
      header: "Pelanggan",
      accessor: "customer_name",
      render: (item) => <span style={{ "font-weight": "600", color: "var(--color-ink)" }}>{item.customer_name}</span>
    },
    {
      header: "Produk",
      accessor: "product_name",
      render: (item) => <span style={{ color: "var(--color-ink-light)", "white-space": "nowrap", overflow: "hidden", "text-overflow": "ellipsis", "max-width": "200px", display: "inline-block" }} title={item.product_name}>{item.product_name}</span>
    },
    {
      header: "Total",
      accessor: "grand_total",
      render: (item) => <span style={{ "font-weight": "700", color: "var(--color-ink)" }}>{formatCurrency(item.grand_total)}</span>
    },
    {
      header: "Status",
      accessor: "status",
      render: (item) => {
        const status = statusBadge(item);
        const payment = paymentBadge(item.payment_status);
        return (
          <div style={{ display: "flex", gap: "0.375rem", "flex-wrap": "wrap" }}>
            <span class={`badge ${status.color}`}>{status.text}</span>
            <span class={`badge ${payment.color}`}>{payment.text}</span>
          </div>
        );
      }
    },
    {
      header: "Aksi",
      accessor: "id",
      render: (item) => (
        <button 
          class="action-btn" 
          style={{ color: "var(--color-ink-light)" }}
          onClick={() => handleViewOrder(item)}
          title="Lihat Detail Pesanan"
        >
          <Eye size={18} />
        </button>
      )
    }
  ];

  const filters: FilterDef[] = [
    { key: "status", label: "Status", options: ORDER_STATUSES },
    { key: "payment_status", label: "Pembayaran", options: PAYMENT_STATUSES.filter((s) => s.value !== "refunded") },
  ];

  return (
    <Layout title="Pesanan">
      <div class="page-header">
        <div>
          <h1 class="page-title">Pesanan</h1>
          <p class="page-subtitle">Lacak dan kelola pesanan pelanggan Anda.</p>
        </div>
      </div>

      <Show when={orders()} fallback={<div class="tile tile-loading">Memuat pesanan...</div>}>
        <DataTable
          columns={columns}
          data={orders()?.data ?? []}
          searchPlaceholder="Cari pesanan..."
          filters={filters}
          pagination={true}
          serverSide={true}
          totalItems={orders()?.meta?.total_items ?? 0}
          currentPage={currentPage()}
          itemsPerPage={itemsPerPage()}
          onPageChange={setCurrentPage}
          onItemsPerPageChange={setItemsPerPage}
        />
      </Show>

      {/* Order Detail Modal */}
      <Modal
        isOpen={isModalOpen()}
        onClose={() => setIsModalOpen(false)}
        title={`Detail Pesanan: ${selectedOrder()?.order_number || ''}`}
      >
        <Show when={selectedOrder()}>
          {(order) => (
            <div style={{ padding: "1.5rem", display: "flex", "flex-direction": "column", gap: "1.25rem" }}>
              
              {/* Order Info Grid */}
              <div style={{ display: "grid", "grid-template-columns": "repeat(auto-fit, minmax(200px, 1fr))", gap: "1rem" }}>
                <div>
                  <div style={{ "font-size": "0.75rem", "font-weight": "700", color: "var(--color-muted)", "text-transform": "uppercase" }}>Nomor Pesanan</div>
                  <div style={{ "font-size": "1rem", "font-weight": "700", color: "var(--color-ink)", "margin-top": "0.25rem" }}>{order().order_number}</div>
                </div>
                <div>
                  <div style={{ "font-size": "0.75rem", "font-weight": "700", color: "var(--color-muted)", "text-transform": "uppercase" }}>Tanggal Transaksi</div>
                  <div style={{ "font-size": "0.95rem", color: "var(--color-ink)", "margin-top": "0.25rem" }}>
                    {new Date(order().ordered_at).toLocaleString('id-ID', { dateStyle: 'long', timeStyle: 'short' })}
                  </div>
                </div>
                <div>
                  <div style={{ "font-size": "0.75rem", "font-weight": "700", color: "var(--color-muted)", "text-transform": "uppercase" }}>Nama Pelanggan</div>
                  <div style={{ "font-size": "0.95rem", "font-weight": "600", color: "var(--color-ink)", "margin-top": "0.25rem" }}>{order().customer_name}</div>
                </div>
                <div>
                  <div style={{ "font-size": "0.75rem", "font-weight": "700", color: "var(--color-muted)", "text-transform": "uppercase" }}>Total Tagihan</div>
                  <div style={{ "font-size": "1rem", "font-weight": "700", color: "var(--color-green-700)", "margin-top": "0.25rem" }}>{formatCurrency(order().grand_total)}</div>
                </div>
              </div>

              <hr style={{ border: "none", "border-top": "1px solid var(--color-border)", margin: "0.5rem 0" }} />

              {/* Items Section */}
              <div>
                <div style={{ "font-size": "0.75rem", "font-weight": "700", color: "var(--color-muted)", "text-transform": "uppercase", "margin-bottom": "0.5rem" }}>Detail Produk</div>
                <div style={{ padding: "1rem", "background-color": "var(--color-sand)", "border-radius": "0.75rem", border: "1px solid var(--color-border)", display: "flex", "flex-direction": "column", gap: "0.75rem" }}>
                  <Show
                    when={!isLoadingDetail()}
                    fallback={<div style={{ color: "var(--color-muted)", "font-size": "0.9rem" }}>Memuat rincian produk...</div>}
                  >
                    <Show
                      when={order().items && order().items!.length > 0}
                      fallback={<div style={{ "font-weight": "600", color: "var(--color-ink)" }}>{order().product_name}</div>}
                    >
                      <For each={order().items}>
                        {(item) => (
                          <div style={{ display: "flex", "justify-content": "space-between", "align-items": "flex-start", gap: "1rem" }}>
                            <div>
                              <div style={{ "font-weight": "600", color: "var(--color-ink)" }}>{item.quantity}x {item.product_name}</div>
                              <Show when={item.variant_label}>
                                <div style={{ "font-size": "0.8rem", color: "var(--color-muted)", "margin-top": "0.125rem" }}>Varian: {item.variant_label}</div>
                              </Show>
                            </div>
                            <div style={{ "font-weight": "700", color: "var(--color-ink)", "white-space": "nowrap" }}>{formatCurrency(item.subtotal)}</div>
                          </div>
                        )}
                      </For>
                    </Show>
                  </Show>
                </div>
              </div>

              <hr style={{ border: "none", "border-top": "1px solid var(--color-border)", margin: "0.5rem 0" }} />

              {/* Shipping */}
              <Show when={order().shipping}>
                {(shipping) => (
                  <div style={{ display: "flex", "flex-direction": "column", gap: "0.75rem" }}>
                    <div style={{ "font-size": "0.75rem", "font-weight": "700", color: "var(--color-muted)", "text-transform": "uppercase" }}>Pengiriman</div>
                    <div style={{ "font-size": "0.95rem", color: "var(--color-ink)", "line-height": 1.5 }}>
                      <div>{shipping().address || "Alamat tidak tercatat"}</div>
                      <div style={{ color: "var(--color-ink-light)" }}>
                        {[shipping().city, shipping().province, shipping().postal_code].filter(Boolean).join(", ")}
                      </div>
                      <div style={{ "margin-top": "0.25rem" }}>
                        {[shipping().courier?.toUpperCase(), shipping().courier_service].filter(Boolean).join(" ") || "Kurir belum dipilih"}
                        {" · Ongkir "}{formatCurrency(shipping().cost)}
                        <Show when={shipping().payment_method === "cod"}>{" · COD"}</Show>
                      </div>
                      <Show when={shipping().notes}>
                        <div style={{ "margin-top": "0.25rem" }}>Catatan: {shipping().notes}</div>
                      </Show>
                    </div>
                    <form onSubmit={handleSaveTracking} style={{ display: "flex", gap: "0.75rem", "flex-wrap": "wrap", "align-items": "flex-end" }}>
                      <div style={{ flex: "1 1 7rem" }}>
                        <label class="form-label" for="order-courier">Kurir</label>
                        <input id="order-courier" name="courier" class="form-input" maxlength={100} value={shipping().courier ?? ""} />
                      </div>
                      <div style={{ flex: "2 1 11rem" }}>
                        <label class="form-label" for="order-tracking">Nomor resi</label>
                        <input id="order-tracking" name="tracking_number" class="form-input" maxlength={100} value={shipping().tracking_number ?? ""} />
                      </div>
                      <button type="submit" class="btn btn-primary" disabled={isUpdating() || ["cancelled", "refunded"].includes(order().status)}>
                        Simpan Resi
                      </button>
                    </form>
                    <p style={{ "font-size": "0.8rem", color: "var(--color-muted)", margin: 0 }}>
                      Pelanggan melihat resi ini di halaman pesanannya. Pesanan yang belum dikirim otomatis pindah ke "Dikirim".
                    </p>
                  </div>
                )}
              </Show>

              <hr style={{ border: "none", "border-top": "1px solid var(--color-border)", margin: "0.5rem 0" }} />

              {/* Payment */}
              <div style={{ display: "flex", "flex-direction": "column", gap: "0.5rem" }}>
                <div style={{ "font-size": "0.75rem", "font-weight": "700", color: "var(--color-muted)", "text-transform": "uppercase" }}>Pembayaran</div>
                <div style={{ display: "flex", "align-items": "center", "justify-content": "space-between", gap: "1rem", "flex-wrap": "wrap" }}>
                  {(() => {
                    const payment = paymentBadge(order().payment_status);
                    return <span class={`badge ${payment.color}`}>{payment.text}</span>;
                  })()}
                  <Show when={canMarkPaid(order())}>
                    <button type="button" class="btn btn-primary" disabled={isUpdating()} onClick={() => setConfirmPaid(true)}>
                      Tandai Dibayar
                    </button>
                  </Show>
                </div>
              </div>

              {/* Status Management */}
              <div style={{ display: "flex", "flex-direction": "column", gap: "0.5rem" }}>
                <label for="order-status" style={{ "font-size": "0.75rem", "font-weight": "700", color: "var(--color-muted)", "text-transform": "uppercase" }}>Ubah Status Pesanan</label>
                <div style={{ display: "flex", "align-items": "center", gap: "1rem" }}>
                  <select
                    id="order-status"
                    class="form-input"
                    style={{ flex: 1 }}
                    value={order().status}
                    disabled={isUpdating()}
                    onChange={(e) => handleStatusChange(e.currentTarget.value)}
                  >
                    <For each={ORDER_STATUSES}>{(s) => <option value={s.value}>{s.label}</option>}</For>
                  </select>
                  <Show when={isUpdating()}>
                    <div style={{ display: "flex", "align-items": "center", gap: "0.5rem", color: "var(--color-muted)", "white-space": "nowrap" }}>
                      <Loader2 class="animate-spin" size={18} />
                      <span style={{ "font-size": "0.875rem" }}>Memperbarui...</span>
                    </div>
                  </Show>
                </div>
              </div>

              {/* Close Button */}
              <div style={{ "padding-top": "1rem", display: "flex", "justify-content": "flex-end" }}>
                <button
                  type="button"
                  onClick={() => setIsModalOpen(false)}
                  style={{ padding: "0.75rem 1.5rem", "background-color": "var(--color-ink)", color: "white", "font-weight": "700", "border-radius": "1rem", border: "none", cursor: "pointer", transition: "opacity 0.2s" }}
                  onMouseEnter={(e) => e.currentTarget.style.opacity = "0.9"}
                  onMouseLeave={(e) => e.currentTarget.style.opacity = "1"}
                >
                  Tutup
                </button>
              </div>

            </div>
          )}
        </Show>
      </Modal>

      <ConfirmModal
        isOpen={confirmPaid()}
        onClose={() => setConfirmPaid(false)}
        onConfirm={handleMarkPaid}
        title="Tandai pesanan lunas?"
        message={`Pastikan pembayaran ${selectedOrder()?.order_number ?? ""} sebesar ${formatCurrency(selectedOrder()?.grand_total ?? 0)} sudah diterima. Pesanan yang masih menunggu akan pindah ke "Diproses".`}
        confirmText="Tandai Dibayar"
        cancelText="Batal"
      />
    </Layout>
  );
}
