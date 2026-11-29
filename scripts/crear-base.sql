-- Se ejecuta como "postgres". Crea el usuario y la base solo si no existen. Variable: clave.
SELECT format('CREATE ROLE siga_app LOGIN PASSWORD %L', :'clave')
 WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'siga_app') \gexec
ALTER ROLE siga_app LOGIN PASSWORD :'clave';
SELECT 'CREATE DATABASE siga OWNER siga_app'
 WHERE NOT EXISTS (SELECT 1 FROM pg_database WHERE datname = 'siga') \gexec
