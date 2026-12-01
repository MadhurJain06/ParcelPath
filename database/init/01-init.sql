-- Passwords are supplied by Docker Compose environment configuration.
\getenv user_db_password USER_DB_PASSWORD
\getenv parcel_db_password PARCEL_DB_PASSWORD
\getenv pickup_db_password PICKUP_DB_PASSWORD
\getenv notification_db_password NOTIFICATION_DB_PASSWORD

CREATE USER user_service WITH LOGIN PASSWORD :'user_db_password';
CREATE USER parcel_service WITH LOGIN PASSWORD :'parcel_db_password';
CREATE USER pickup_service WITH LOGIN PASSWORD :'pickup_db_password';
CREATE USER notification_service WITH LOGIN PASSWORD :'notification_db_password';

CREATE DATABASE parcelpath_users OWNER user_service;
CREATE DATABASE parcelpath_parcels OWNER parcel_service;
CREATE DATABASE parcelpath_pickups OWNER pickup_service;
CREATE DATABASE parcelpath_notifications OWNER notification_service;
