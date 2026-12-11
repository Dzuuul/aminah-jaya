import { createResource, For, Show } from "solid-js";
import { A } from "@solidjs/router";
import {
  ShoppingBag,
  Users,
  TrendingUp,
  ArrowUpRight,
  ArrowRight,
  Package
} from "lucide-solid";
import Layout from "../components/Layout";
import StatCard from "../components/StatCard";
import { getDashboardStats, getRecentOrders, getPerformanceStats, getUserProfile, formatCurrency, authToken } from "../lib/api";

const ORDER_STATUS: Record<string, { label: string; badge: string }> = {
  paid: { label: "Dibayar", badge: "badge-green" },
  shipped: { label: "Dikirim", badge: "badge-blue" },
};

export default function Dashboard() {
  const [stats] = createResource(authToken, () => getDashboardStats());
  const [recentOrders] = createResource(authToken, () => getRecentOrders());
  const [performance] = createResource(authToken, () => getPerformanceStats());
  const [user] = createResource(authToken, () => getUserProfile());

  const formatChange = (val?: number) => {
    if (val === undefined) return "+0%";
    return val > 0 ? `+${val}%` : `${val}%`;
  };

  const getTimeData = () => {
    const hour = new Date().getHours();
    if (hour >= 5 && hour < 11) return { greeting: "Selamat Pagi", context: "pagi ini" };
    if (hour >= 11 && hour < 15) return { greeting: "Selamat Siang", context: "siang ini" };
    if (hour >= 15 && hour < 18) return { greeting: "Selamat Sore", context: "sore ini" };
    return { greeting: "Selamat Malam", context: "malam ini" };
  };

  const timeData = getTimeData();
  const orderStatus = (status: string) => ORDER_STATUS[status] ?? { label: "Menunggu", badge: "badge-orange" };

  return (
    <Layout title="Ringkasan">
      <div class="page-header">
        <div>
          <h1 class="page-title">
            {timeData.greeting}, <Show when={user()} fallback="Aminah">{user()!.name}</Show>! 👋
          </h1>
          <p class="page-subtitle">Berikut adalah ringkasan aktivitas toko Anda {timeData.context}.</p>
        </div>
      </div>

      <div class="bento">
        <Show when={stats()} fallback={<div class="tile tile-loading span-12">Memuat statistik...</div>}>
          <StatCard
            class="span-3"
            tone="butter"
            label="Total Pendapatan"
            value={formatCurrency(stats()!.total_revenue)}
            change={formatChange(stats()!.revenue_change)}
            icon={TrendingUp}
          />
          <StatCard
            class="span-3"
            label="Pesanan"
            value={stats()!.total_orders.toString()}
            change={formatChange(stats()!.orders_change)}
            icon={ShoppingBag}
          />
          <StatCard
            class="span-3"
            label="Pelanggan Baru"
            value={stats()!.new_customers.toString()}
            change={formatChange(stats()!.customers_change)}
            icon={Users}
          />
          <StatCard
            class="span-3"
            label="Stok Barang"
            value={stats()!.stock_items.toString()}
            change={formatChange(stats()!.stock_change)}
            icon={Package}
          />
        </Show>

        <section class="tile span-8">
          <div class="tile-head">
            <h3 class="tile-title">Pesanan Terbaru</h3>
            <A href="/orders" class="tile-more">
              Lihat semua <ArrowRight />
            </A>
          </div>
          <Show when={recentOrders()} fallback={<p class="tile-muted">Memuat pesanan terbaru...</p>}>
            <Show when={recentOrders()!.length > 0} fallback={<p class="tile-muted">Belum ada pesanan.</p>}>
              <div class="data-table-wrapper">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th>Nomor Pesanan</th>
                      <th>Pelanggan</th>
                      <th>Produk</th>
                      <th>Total</th>
                      <th>Status</th>
                    </tr>
                  </thead>
                  <tbody>
                    <For each={recentOrders()}>
                      {(order) => (
                        <tr>
                          <td style={{ "font-weight": "700", "white-space": "nowrap" }}>{order.order_number}</td>
                          <td style={{ color: "var(--color-ink-light)", "white-space": "nowrap" }}>{order.customer_name}</td>
                          <td style={{ color: "var(--color-ink-light)", "max-width": "200px", "white-space": "nowrap", overflow: "hidden", "text-overflow": "ellipsis" }} title={order.product_name}>{order.product_name}</td>
                          <td style={{ "font-weight": "700", "white-space": "nowrap" }}>{formatCurrency(order.grand_total)}</td>
                          <td>
                            <span class={`badge ${orderStatus(order.status).badge}`}>{orderStatus(order.status).label}</span>
                          </td>
                        </tr>
                      )}
                    </For>
                  </tbody>
                </table>
              </div>
            </Show>
          </Show>
        </section>

        <section class="tile tile--green span-4">
          <h3 class="tile-title">Peningkatan Performa</h3>
          <Show when={performance()} fallback={<p class="perf-text">Memuat performa...</p>}>
            <p class="perf-text">
              Penjualan Anda naik {performance()!.sales_growth.toFixed(0)}% dibanding bulan lalu. Terus tingkatkan!
            </p>

            <div class="perf-list">
              <div class="perf-row">
                <span class="perf-icon"><TrendingUp /></span>
                <div>
                  <b>Produk Terlaris</b>
                  <small>{performance()!.top_selling_product}</small>
                </div>
              </div>
              <div class="perf-row">
                <span class="perf-icon perf-icon--mint"><ArrowUpRight /></span>
                <div>
                  <b>Tingkat Konversi</b>
                  <small>
                    {performance()!.conversion_rate.toFixed(1)}% ({performance()!.conversion_rate > 3 ? 'Tinggi' : 'Rata-rata'})
                  </small>
                </div>
              </div>
            </div>
          </Show>
        </section>
      </div>
    </Layout>
  );
}
