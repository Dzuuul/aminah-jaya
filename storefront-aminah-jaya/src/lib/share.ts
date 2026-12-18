/**
 * Bagikan halaman ini lewat menu berbagi perangkat, atau salin tautannya bila menu itu tidak ada.
 * Mengembalikan pesan untuk ditampilkan; null bila tidak ada yang perlu dikatakan.
 */
export async function sharePage(title: string): Promise<string | null> {
  const url = window.location.href.split("#")[0];
  if (navigator.share) {
    try {
      await navigator.share({ title, url });
    } catch {
      // Pembeli menutup menu berbagi.
    }
    return null;
  }
  try {
    await navigator.clipboard.writeText(url);
    return "Tautan disalin";
  } catch {
    return "Tautan tidak bisa disalin di browser ini";
  }
}
