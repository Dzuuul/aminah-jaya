import { createSignal, JSX, onCleanup, onMount, Show } from "solid-js";
import { A } from "@solidjs/router";
import { ArrowLeft, ChevronRight, Menu, Search } from "lucide-solid";
import Sidebar from "./Sidebar";
import { sidebarFolded } from "../lib/sidebarStore";
import { setIsSearchOpen } from "../lib/searchStore";

export default function Layout(props: { children: JSX.Element, title?: string, onBack?: () => void }) {
  const [isSidebarOpen, setIsSidebarOpen] = createSignal(false);

  const handleKeyDown = (e: KeyboardEvent) => {
    if ((e.metaKey || e.ctrlKey) && e.key === "k") {
      e.preventDefault();
      setIsSearchOpen(true);
    }
  };

  onMount(() => window.addEventListener("keydown", handleKeyDown));
  onCleanup(() => window.removeEventListener("keydown", handleKeyDown));

  return (
    <div class={`app-container ${sidebarFolded() ? "is-folded" : ""}`}>
      <div
        class={`sidebar-scrim ${isSidebarOpen() ? "is-open" : ""}`}
        onClick={() => setIsSidebarOpen(false)}
      />

      <Sidebar isOpen={isSidebarOpen()} onClose={() => setIsSidebarOpen(false)} />

      <main class="main-content">
        <div class="mobile-bar">
          <button class="canvas-icon-btn" onClick={() => setIsSidebarOpen(true)} aria-label="Buka menu">
            <Menu />
          </button>
          <A href="/" class="mobile-bar-brand">
            <img src="/logo.png" alt="" />
            <span>Aminah Jaya</span>
          </A>
          <span class="mobile-bar-spacer" />
          <button class="canvas-icon-btn" onClick={() => setIsSearchOpen(true)} aria-label="Cari">
            <Search />
          </button>
        </div>

        <nav class="page-crumbs" aria-label="Breadcrumb">
          <Show when={props.onBack}>
            <button class="crumb-back" onClick={props.onBack} aria-label="Kembali">
              <ArrowLeft />
            </button>
          </Show>
          <A href="/">Aminah Jaya</A>
          <ChevronRight />
          <span aria-current="page">{props.title || "Ringkasan"}</span>
        </nav>

        <div class="content-area">
          {props.children}
        </div>
      </main>
    </div>
  );
}
