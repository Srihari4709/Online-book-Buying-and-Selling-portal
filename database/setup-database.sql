-- ========================================================
-- ExamNest Database Initialization Script
-- ========================================================
-- Run this script in MySQL Workbench or via MySQL CLI:
-- mysql -u root -p < setup-database.sql

-- 1. Create Database
CREATE DATABASE IF NOT EXISTS examnest
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

-- 2. Create User and Grant Permissions
-- Note: 'pass' matches the application.properties default
CREATE USER IF NOT EXISTS 'examnest_user'@'localhost' IDENTIFIED BY 'pass';
ALTER USER 'examnest_user'@'localhost' IDENTIFIED BY 'pass';
GRANT ALL PRIVILEGES ON examnest.* TO 'examnest_user'@'localhost';

-- Also grant for remote / 127.0.0.1 if needed
CREATE USER IF NOT EXISTS 'examnest_user'@'%' IDENTIFIED BY 'pass';
ALTER USER 'examnest_user'@'%' IDENTIFIED BY 'pass';
GRANT ALL PRIVILEGES ON examnest.* TO 'examnest_user'@'%';

FLUSH PRIVILEGES;

-- Verification
USE examnest;
SELECT 'ExamNest database ready!' AS Status;
