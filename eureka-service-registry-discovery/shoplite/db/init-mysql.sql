-- ShopLite local MySQL setup. Replace 'changeme', then set DB_PASSWORD to match when starting each service.
-- One schema AND one user per service: each user can touch only its own database.

CREATE DATABASE IF NOT EXISTS shoplite_catalog;
CREATE USER IF NOT EXISTS 'catalog_app'@'localhost' IDENTIFIED BY 'changeme';
GRANT ALL PRIVILEGES ON shoplite_catalog.* TO 'catalog_app'@'localhost';

CREATE DATABASE IF NOT EXISTS shoplite_order;
CREATE USER IF NOT EXISTS 'order_app'@'localhost' IDENTIFIED BY 'changeme';
GRANT ALL PRIVILEGES ON shoplite_order.* TO 'order_app'@'localhost';
