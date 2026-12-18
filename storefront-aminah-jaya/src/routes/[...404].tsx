import { Title } from "@solidjs/meta";
import { A } from "@solidjs/router";
import { HttpStatusCode } from "@solidjs/start";
import Navbar from "~/components/Navbar";
import Footer from "~/components/Footer";

export default function NotFound() {
  return (
    <>
      <Title>Halaman Tidak Ditemukan | Aminah Jaya</Title>
      <HttpStatusCode code={404} />
      <Navbar />
      <main class="pd-container pd-missing">
        <h1 class="pd-title">Halaman tidak ditemukan</h1>
        <p class="pd-desc">Halaman ini sudah dipindahkan atau alamatnya salah ketik.</p>
        <div class="pd-contact-row" style={{ "justify-content": "center" }}>
          <A href="/shop" class="btn btn-primary">Buka katalog</A>
          <A href="/" class="btn btn-outline">Ke beranda</A>
        </div>
      </main>
      <Footer />
    </>
  );
}
