--liquibase formatted sql
--changeset coworking:002
INSERT INTO zones(name, floor, description, open_time, close_time) VALUES
 ('Открытая зона', 1, 'Рабочие столы для индивидуальной работы', '08:00', '22:00'),
 ('Переговорные', 2, 'Помещения для встреч и командной работы', '09:00', '21:00'),
 ('Тихая зона', 2, 'Рабочие места и кабинеты без звонков', '09:00', '21:00');
INSERT INTO amenities(name, description) VALUES
 ('Монитор', 'Внешний монитор с HDMI'), ('Проектор', 'Для презентаций'),
 ('Доска', 'Маркерная доска'), ('Розетки', 'Розетки у рабочего места');
INSERT INTO tariffs(name, discount_percent, description) VALUES
 ('Базовый', 0, 'Почасовая цена по каталогу'), ('Постоянный клиент', 10, 'Скидка 10 %'),
 ('Корпоративный', 20, 'Скидка 20 % на срок назначения');
INSERT INTO holidays(holiday_date, name) VALUES
 ('2026-12-31', 'Выходной день'), ('2027-01-01', 'Новый год');
INSERT INTO workspaces(zone_id, code, name, type, capacity, price_per_hour, description, active) VALUES
 (1,'OS-01','Стол у окна','OPEN_DESK',1,250,'Место для работы с ноутбуком',TRUE),
 (1,'OS-02','Рабочий стол с монитором','FIXED_DESK',1,350,'Стол с внешним экраном',TRUE),
 (1,'OS-03','Стол на двоих','OPEN_DESK',2,480,'Два рабочих места рядом',TRUE),
 (2,'MR-01','Переговорная Север','MEETING_ROOM',6,1200,'Для встреч и презентаций',TRUE),
 (2,'MR-02','Переговорная Восток','MEETING_ROOM',10,1700,'Для больших команд',TRUE),
 (3,'QD-01','Тихий стол','FIXED_DESK',1,420,'Место для сосредоточенной работы',TRUE),
 (3,'OF-01','Кабинет','OFFICE',4,980,'Отдельное помещение для команды',TRUE);
INSERT INTO workspace_amenities(workspace_id, amenity_id) VALUES
 (1,4),(2,1),(2,4),(3,4),(4,2),(4,3),(5,2),(5,3),(6,1),(6,4),(7,3),(7,4);
