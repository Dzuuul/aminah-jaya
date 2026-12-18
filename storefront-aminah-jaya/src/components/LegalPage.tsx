import { createResource, Show } from "solid-js";
import { Title } from "@solidjs/meta";
import Navbar from "~/components/Navbar";
import Footer from "~/components/Footer";
import { fetchPublic } from "~/lib/catalog";
import { parseMarkdown } from "~/lib/markdown";

type LegalContent = { title_id: string; content_id: string };

/** Halaman kebijakan; isinya diatur admin di CMS. */
export default function LegalPage(props: { name: "terms" | "privacy" | "refund"; title: string }) {
  const [content] = createResource(
    () => props.name,
    (name) => fetchPublic<LegalContent | null>(`/api/legal/${name}`, null),
  );

  return (
    <>
      <Title>{`${props.title} | Aminah Jaya`}</Title>
      <Navbar />
      <main class="legal-page">
        <div class="legal-container">
          <Show
            when={content()}
            fallback={<p class="legal-status">Halaman ini belum bisa dimuat. Coba lagi sebentar lagi.</p>}
          >
            <h1 class="legal-title">{content()!.title_id}</h1>
            <div class="legal-content" innerHTML={parseMarkdown(content()!.content_id)} />
          </Show>
        </div>
      </main>
      <Footer />
    </>
  );
}
