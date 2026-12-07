-- Local MySQL setup for the REST-communication project. Placeholder password 'changeme': local learning only.

CREATE DATABASE IF NOT EXISTS rest_catalog;
CREATE USER IF NOT EXISTS 'rest_catalog_app'@'localhost' IDENTIFIED BY 'changeme';
GRANT ALL PRIVILEGES ON rest_catalog.* TO 'rest_catalog_app'@'localhost';

CREATE DATABASE IF NOT EXISTS rest_order;
CREATE USER IF NOT EXISTS 'rest_order_app'@'localhost' IDENTIFIED BY 'changeme';
GRANT ALL PRIVILEGES ON rest_order.* TO 'rest_order_app'@'localhost';
