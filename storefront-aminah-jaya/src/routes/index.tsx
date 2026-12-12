import { Title, Meta } from "@solidjs/meta";
import Navbar from "~/components/Navbar";
import Footer from "~/components/Footer";
import HomeHero from "~/components/home/HomeHero";
import TrustBar from "~/components/home/TrustBar";
import FlashSaleRail from "~/components/home/FlashSaleRail";
import ProductShowcase from "~/components/home/ProductShowcase";
import PromoBanner from "~/components/home/PromoBanner";
import CategoryGrid from "~/components/home/CategoryGrid";
import BrandSpotlight from "~/components/home/BrandSpotlight";
import JournalSection from "~/components/home/JournalSection";
import AboutStore from "~/components/home/AboutStore";
import HelpStrip from "~/components/home/HelpStrip";
import { createResource } from "solid-js";
import {
  fetchActiveFlashSale,
  fetchBanners,
  fetchCatalogCategories,
  fetchCatalogProducts,
  fetchLatestBlogs,
} from "~/lib/catalog";

export default function Home() {
  const [products] = createResource(fetchCatalogProducts);
  const [categories] = createResource(fetchCatalogCategories);
  const [banners] = createResource(fetchBanners);
  const [flashSale] = createResource(fetchActiveFlashSale);
  const [posts] = createResource(fetchLatestBlogs);

  return (
    <>
      <Title>Aminah Jaya | Toko Online Herbal, Kosmetik & Fashion Premium Terpercaya</Title>

      {/* SEO & Standard Meta Tags */}
      <Meta name="description" content="Belanja produk kesehatan herbal premium (Laili WAITEU), fashion muslim berkualitas, kosmetik kecantikan, dan kebutuhan harian terbaik hanya di Aminah Jaya. Transaksi cepat dan mudah langsung via WhatsApp!" />
      <Meta name="keywords" content="aminah jaya, toko online aminah jaya, laili waiteu reseller, herbal premium, fashion muslimah, busana muslim, kosmetik kecantikan, belanja whatsapp" />
      <Meta name="author" content="Aminah Jaya" />
      <Meta name="theme-color" content="#1a5c42" />

      {/* Open Graph (Facebook / WA / Telegram) */}
      <Meta property="og:title" content="Aminah Jaya — Toko Online Herbal, Kosmetik & Fashion Premium" />
      <Meta property="og:description" content="Belanja produk herbal premium, fashion muslim, dan kosmetik berkualitas terbaik di Aminah Jaya. Cepat, aman, dan mudah langsung via WhatsApp!" />
      <Meta property="og:image" content="https://aminahjaya.com/ogv2.jpg" />
      <Meta property="og:image:width" content="1200" />
      <Meta property="og:image:height" content="630" />
      <Meta property="og:type" content="website" />
      <Meta property="og:url" content="https://aminahjaya.com" />
      <Meta property="og:site_name" content="Aminah Jaya" />

      {/* Twitter Card */}
      <Meta name="twitter:card" content="summary_large_image" />
      <Meta name="twitter:title" content="Aminah Jaya — Toko Online Herbal & Fashion Premium" />
      <Meta name="twitter:description" content="Belanja herbal premium, fashion muslim, dan kosmetik berkualitas terbaik. Transaksi cepat & mudah via WhatsApp." />
      <Meta name="twitter:image" content="https://aminahjaya.com/ogv2.jpg" />

      <Navbar />
      <main class="home">
        <HomeHero flashSale={flashSale()} />
        <TrustBar />
        <FlashSaleRail data={flashSale()} products={products()} />
        <ProductShowcase
          products={products()}
          categories={categories()}
          loading={products.loading}
        />
        <PromoBanner banners={banners()} loading={banners.loading} />
        <CategoryGrid categories={categories()} loading={categories.loading} />
        <BrandSpotlight products={products()} />
        <JournalSection posts={posts()} />
        <AboutStore />
        <HelpStrip />
      </main>
      <Footer />
    </>
  );
}
