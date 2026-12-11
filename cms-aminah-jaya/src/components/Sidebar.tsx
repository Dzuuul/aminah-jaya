import {
  LayoutDashboard,
  Bell,
  ShoppingBag,
  Users,
  Settings,
  Package,
  LogOut,
  X,
  Zap,
  FileText,
  LayoutGrid,
  Image,
  Ticket,
  Shield,
  ChevronsLeft,
  ChevronsRight,
  Folder,
  Search
} from "lucide-solid";

import { A, useLocation, useNavigate } from "@solidjs/router";
import { For, Show } from "solid-js";
import { sidebarFolded, toggleSidebarFolded } from "../lib/sidebarStore";
import { setIsSearchOpen } from "../lib/searchStore";
import { updateToken, UserProfile } from "../lib/api";

type NavItem = { href: string; icon: any; label: string; exact?: boolean };

const NAV_SECTIONS: { label: string; items: NavItem[] }[] = [
  {
    label: "Utama",
    items: [
      { href: "/", icon: LayoutDashboard, label: "Dashboard", exact: true },
      { href: "/notifications", icon: Bell, label: "Notifikasi" },
    ],
  },
  {
    label: "Katalog",
    items: [
      { href: "/products", icon: ShoppingBag, label: "Produk" },
      { href: "/categories", icon: LayoutGrid, label: "Kategori" },
      { href: "/collections", icon: Folder, label: "Koleksi" },
    ],
  },
  {
    label: "Pemasaran",
    items: [
      { href: "/flash-sales", icon: Zap, label: "Flash Sale" },
      { href: "/blogs", icon: FileText, label: "Blog" },
      { href: "/banners", icon: Image, label: "Banner" },
      { href: "/coupons", icon: Ticket, label: "Kupon" },
    ],
  },
  {
    label: "Penjualan",
    items: [
      { href: "/orders", icon: Package, label: "Pesanan" },
      { href: "/customers", icon: Users, label: "Pelanggan" },
    ],
  },
  {
    label: "Sistem",
    items: [
      { href: "/legal", icon: Shield, label: "Dokumen Legal" },
      { href: "/settings", icon: Settings, label: "Pengaturan" },
    ],
  },
];

function storedUser(): UserProfile | null {
  try {
    return JSON.parse(localStorage.getItem("user") || "null");
  } catch {
    return null;
  }
}

function initials(name: string) {
  return name
    .split(/\s+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0].toUpperCase())
    .join("") || "AD";
}

export default function Sidebar(props: { isOpen: boolean, onClose: () => void }) {
  const location = useLocation();
  const navigate = useNavigate();
  const user = storedUser();
  const userName = user?.name || "Admin";

  const isActive = (item: NavItem) =>
    item.exact ? location.pathname === item.href : location.pathname.startsWith(item.href);

  const handleLogout = () => {
    updateToken(null);
    localStorage.removeItem("user");
    navigate("/login", { replace: true });
  };

  const openSearch = () => {
    props.onClose();
    setIsSearchOpen(true);
  };

  return (
    <aside
      class={`sidebar ${props.isOpen ? "is-open" : ""} ${sidebarFolded() ? "is-folded" : ""}`}
      aria-label="Navigasi utama"
    >
      <div class="sidebar-header">
        <A href="/" class="sidebar-brand" title="Aminah Jaya">
          <img src="/logo.png" alt="Logo" />
          <b>Aminah Jaya</b>
        </A>
        <button
          class="sidebar-fold-btn"
          onClick={toggleSidebarFolded}
          title={sidebarFolded() ? "Buka Sidebar" : "Lipat Sidebar"}
          aria-label={sidebarFolded() ? "Buka Sidebar" : "Lipat Sidebar"}
        >
          <Show when={sidebarFolded()} fallback={<ChevronsLeft />}>
            <ChevronsRight />
          </Show>
        </button>
        <button class="sidebar-close-btn" onClick={props.onClose} aria-label="Tutup menu">
          <X />
        </button>
      </div>

      <button class="sidebar-search" onClick={openSearch} title="Cari (Ctrl+K)">
        <Search />
        <span class="sidebar-search-label">Cari sesuatu...</span>
        <span class="kbd">⌘K</span>
      </button>

      <nav class="sidebar-nav">
        <For each={NAV_SECTIONS}>
          {(section) => (
            <>
              <p class="sidebar-section">{section.label}</p>
              <For each={section.items}>
                {(item) => (
                  <A
                    href={item.href}
                    class={`sidebar-link ${isActive(item) ? "active" : ""}`}
                    activeClass=""
                    inactiveClass=""
                    title={sidebarFolded() ? item.label : undefined}
                    aria-current={isActive(item) ? "page" : undefined}
                    onClick={props.onClose}
                  >
                    <item.icon />
                    <span class="sidebar-link-label">{item.label}</span>
                  </A>
                )}
              </For>
            </>
          )}
        </For>
      </nav>

      <div class="sidebar-footer">
        <A
          href="/profile"
          class={`sidebar-user ${location.pathname === "/profile" ? "active" : ""}`}
          activeClass=""
          inactiveClass=""
          title="Lihat Profil"
          onClick={props.onClose}
        >
          <span class="avatar">{initials(userName)}</span>
          <span class="sidebar-user-text">
            <b>{userName}</b>
            <small>{user?.email || "Administrator"}</small>
          </span>
        </A>
        <button onClick={handleLogout} class="sidebar-logout-btn" title="Keluar" aria-label="Keluar">
          <LogOut />
        </button>
      </div>
    </aside>
  );
}
