-- Default data, applied once on first run.
INSERT OR IGNORE INTO category (name, kind, color_hex, icon_code) VALUES
 ('Food & Dining',     'EXPENSE', '#F5A26C', 'fas-utensils'),
 ('Groceries',         'EXPENSE', '#7BD88F', 'fas-shopping-basket'),
 ('Transport',         'EXPENSE', '#6C8EF5', 'fas-bus'),
 ('Rent & Housing',    'EXPENSE', '#B07CF5', 'fas-home'),
 ('Utilities & Bills', 'EXPENSE', '#F5D76C', 'fas-bolt'),
 ('Health',            'EXPENSE', '#F56C6C', 'fas-heartbeat'),
 ('Shopping',          'EXPENSE', '#F56CC0', 'fas-shopping-bag'),
 ('Entertainment',     'EXPENSE', '#6CE5F5', 'fas-film'),
 ('Travel',            'EXPENSE', '#6CF5C0', 'fas-plane'),
 ('Education',         'EXPENSE', '#8F9BF5', 'fas-graduation-cap'),
 ('Other',             'EXPENSE', '#9AA0A6', 'fas-ellipsis-h'),
 ('Salary',            'INCOME',  '#4CD6A0', 'fas-briefcase'),
 ('Allowance',         'INCOME',  '#7BD88F', 'fas-hand-holding-usd'),
 ('Side Income',       'INCOME',  '#6CE5F5', 'fas-laptop-code'),
 ('Gift',              'INCOME',  '#F56CC0', 'fas-gift'),
 ('Other Income',      'INCOME',  '#9AA0A6', 'fas-plus-circle');

INSERT OR IGNORE INTO payment_method (name) VALUES
 ('Cash'), ('UPI'), ('Debit Card'), ('Credit Card'), ('Bank Transfer');

INSERT OR IGNORE INTO app_setting (key, value) VALUES
 ('currency_code',         'INR'),
 ('locale_tag',            'en-IN'),
 ('opening_balance_minor', '0'),
 ('theme_id',              'dark-obsidian'),
 ('custom_accent_hex',     ''),
 ('custom_background_hex', '');
