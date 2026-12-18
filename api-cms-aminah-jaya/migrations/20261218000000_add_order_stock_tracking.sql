-- Pesanan sekarang memotong stok produk dan kuota flash sale saat dibuat, dan mengembalikannya
-- saat dibatalkan. stock_deducted_at = NULL berarti pesanan tidak sedang menahan stok; semua
-- pesanan lama NULL karena dulu stok memang tidak pernah dipotong.
ALTER TABLE orders ADD COLUMN stock_deducted_at TIMESTAMP WITH TIME ZONE;

-- Item yang dibeli dengan harga flash sale, supaya kuotanya bisa dikembalikan.
ALTER TABLE order_items
    ADD COLUMN flash_sale_item_id UUID REFERENCES flash_sale_items(id) ON DELETE SET NULL;
