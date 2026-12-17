-- Local MySQL setup for the RabbitMQ project. Placeholder password 'changeme': local learning only.

CREATE DATABASE IF NOT EXISTS mq_catalog;
CREATE USER IF NOT EXISTS 'mq_catalog_app'@'localhost' IDENTIFIED BY 'changeme';
GRANT ALL PRIVILEGES ON mq_catalog.* TO 'mq_catalog_app'@'localhost';

CREATE DATABASE IF NOT EXISTS mq_order;
CREATE USER IF NOT EXISTS 'mq_order_app'@'localhost' IDENTIFIED BY 'changeme';
GRANT ALL PRIVILEGES ON mq_order.* TO 'mq_order_app'@'localhost';
