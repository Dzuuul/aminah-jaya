-- Tambah dukungan varian terstruktur (warna dengan gambar + ukuran) dan info khusus
-- produk non-pakaian (BPOM, netto, masa simpan). product_type dipakai sebagai flag
-- eksplisit dari CMS, menggantikan tebakan nama kategori yang dipakai frontend sebelumnya.
ALTER TABLE products
    ADD COLUMN product_type VARCHAR(20) NOT NULL DEFAULT 'general',
    ADD COLUMN colors       JSONB       DEFAULT '[]',
    ADD COLUMN sizes        JSONB       DEFAULT '[]',
    ADD COLUMN bpom_number  VARCHAR(100),
    ADD COLUMN net_weight   VARCHAR(50),
    ADD COLUMN expiry_info  VARCHAR(150);

ALTER TABLE products
    ADD CONSTRAINT products_product_type_check CHECK (product_type IN ('fashion', 'food_beverage', 'general'));

COMMENT ON COLUMN products.product_type IS 'fashion = pakaian (pakai colors+sizes+size chart di dosage), food_beverage = makanan/minuman (pakai bpom_number/net_weight/expiry_info + variants_chips sbg rasa), general = default lama (variants_chips + certifications bebas)';
COMMENT ON COLUMN products.colors IS 'Untuk product_type=fashion: [{"name":"Merah","image_url":"https://..."}] — memilih warna di storefront otomatis mengganti gambar utama';
COMMENT ON COLUMN products.sizes IS 'Untuk product_type=fashion: array label ukuran ["S","M","L","XL"], tanpa harga/stok terpisah';
COMMENT ON COLUMN products.bpom_number IS 'Untuk product_type=food_beverage: nomor registrasi BPOM, mis. "BPOM RI MD 123456789012"';
COMMENT ON COLUMN products.net_weight IS 'Untuk product_type=food_beverage: berat/isi bersih (netto), mis. "250 ml" atau "500 gram"';
COMMENT ON COLUMN products.expiry_info IS 'Untuk product_type=food_beverage: masa simpan/kedaluwarsa, mis. "12 bulan sejak tanggal produksi"';

-- Snapshot pilihan warna/ukuran/varian agar tercantum di keranjang & favorit,
-- lalu ikut disalin ke order_items.variant_label (kolom ini sudah ada sejak awal
-- tapi belum pernah diisi karena belum ada input varian di cart).
ALTER TABLE cart_items ADD COLUMN variant_label VARCHAR(200);
ALTER TABLE customer_favorites ADD COLUMN variant_label VARCHAR(200);

-- Longgarkan unique constraint supaya varian berbeda dari produk yang sama
-- dianggap baris terpisah di cart & favorit.
ALTER TABLE cart_items DROP CONSTRAINT IF EXISTS cart_items_customer_id_product_id_key;
ALTER TABLE cart_items ADD CONSTRAINT cart_items_customer_product_variant_key UNIQUE (customer_id, product_id, variant_label);

ALTER TABLE customer_favorites DROP CONSTRAINT IF EXISTS customer_favorites_customer_id_product_id_folder_name_key;
ALTER TABLE customer_favorites ADD CONSTRAINT customer_favorites_customer_product_folder_variant_key UNIQUE (customer_id, product_id, folder_name, variant_label);
