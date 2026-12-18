import { Meta, Title } from "@solidjs/meta";
import Navbar from "~/components/Navbar";
import Footer from "~/components/Footer";
import AboutStore from "~/components/home/AboutStore";
import HelpStrip from "~/components/home/HelpStrip";

export default function About() {
  return (
    <>
      <Title>Tentang Kami | Aminah Jaya</Title>
      <Meta
        name="description"
        content="Aminah Jaya adalah toko keluarga dari Kediri yang menyediakan produk kesehatan, busana muslim, dan perlengkapan harian."
      />
      <Navbar />
      <main class="home">
        <AboutStore level={1} />
        <HelpStrip />
      </main>
      <Footer />
    </>
  );
}
