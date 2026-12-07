-- 啟動時放入嘅測試資料（同之前 ConcurrentHashMap 入面嘅一樣）
INSERT INTO orders (id, customer_id, status) VALUES
  ('A123', 'alice', '已出貨，預計 12 月 8 日送達'),
  ('A124', 'alice', '處理中'),
  ('B999', 'bob',   '已送達');

INSERT INTO order_items (order_id, name, quantity) VALUES
  ('A123', '機械鍵盤', 1),
  ('A124', '無線滑鼠', 1),
  ('B999', '27 吋顯示器', 1);
