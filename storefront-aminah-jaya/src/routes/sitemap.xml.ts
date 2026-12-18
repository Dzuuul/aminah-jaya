import { fetchBlogs, fetchCatalogCategories, fetchCatalogProducts } from "~/lib/catalog";
import { SITE_URL, categoryHref } from "~/lib/store-info";

const PAGES = [
  "/",
  "/shop",
  "/blog",
  "/about",
  "/zona-pengguna-baru",
  "/kebijakan-pengembalian",
  "/syarat-ketentuan",
  "/kebijakan-privasi",
];

const escapeXml = (text: string) =>
  text.replace(/[<>&'"]/g, (c) => `&#${c.charCodeAt(0)};`);

export async function GET() {
  const [products, categories, posts] = await Promise.all([
    fetchCatalogProducts(),
    fetchCatalogCategories(),
    fetchBlogs(),
  ]);
  const paths = [
    ...PAGES,
    ...categories.map(categoryHref),
    ...products.map((p) => `/product/${p.slug}`),
    ...posts.map((p) => `/blog/${p.id}`),
  ];
  const urls = paths.map((path) => `<url><loc>${escapeXml(encodeURI(SITE_URL + path))}</loc></url>`);

  return new Response(
    `<?xml version="1.0" encoding="UTF-8"?>\n<urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">${urls.join("")}</urlset>`,
    { headers: { "Content-Type": "application/xml; charset=utf-8", "Cache-Control": "public, max-age=3600" } },
  );
}
