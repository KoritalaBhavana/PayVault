\getenv auth_db_user AUTH_DB_USER
\getenv auth_db_password AUTH_DB_PASSWORD
\getenv user_db_user USER_DB_USER
\getenv user_db_password USER_DB_PASSWORD
\getenv wallet_db_user WALLET_DB_USER
\getenv wallet_db_password WALLET_DB_PASSWORD
\getenv transaction_db_user TRANSACTION_DB_USER
\getenv transaction_db_password TRANSACTION_DB_PASSWORD

CREATE ROLE :"auth_db_user" WITH LOGIN PASSWORD :'auth_db_password';
CREATE DATABASE payvault_auth_db OWNER :"auth_db_user";

CREATE ROLE :"user_db_user" WITH LOGIN PASSWORD :'user_db_password';
CREATE DATABASE payvault_user_db OWNER :"user_db_user";

CREATE ROLE :"wallet_db_user" WITH LOGIN PASSWORD :'wallet_db_password';
CREATE DATABASE payvault_wallet_db OWNER :"wallet_db_user";

CREATE ROLE :"transaction_db_user" WITH LOGIN PASSWORD :'transaction_db_password';
CREATE DATABASE transaction_db OWNER :"transaction_db_user";
