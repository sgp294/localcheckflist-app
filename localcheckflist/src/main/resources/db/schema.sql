-------------------------------------------------------------------
-- Tablas SIN dependencias
-------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS artwork (
  artwork_id INTEGER PRIMARY KEY AUTOINCREMENT,
  type TEXT NOT NULL CHECK (type IN ('FILM','SERIE','VIDEOGAME','BOOK')),
  title TEXT NOT NULL,
  image TEXT,
  duration REAL,          -- Film, Serie, Videogame
  num_season INTEGER,     -- solo Serie
  num_episode INTEGER,    -- solo Serie
  pages INTEGER,          -- solo Book
  chapters INTEGER,       -- solo Book
  CHECK (type = 'SERIE' OR (num_season IS NULL AND num_episode IS NULL)),
  CHECK (type = 'BOOK'  OR (pages IS NULL AND chapters IS NULL))
);

CREATE TABLE IF NOT EXISTS category (
  category_id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS franchise (
  franchise_id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE
);

CREATE TABLE IF NOT EXISTS gamePlatform (
  gamePlatform_id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE,
  image TEXT
);

CREATE TABLE IF NOT EXISTS whereToSee (
  whereToSee_id INTEGER PRIMARY KEY AUTOINCREMENT,
  name TEXT NOT NULL UNIQUE,
  image TEXT
);

---------------------------------------------------------------------
-- Tablas CON dependencias
---------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS Review (
    review_id INTEGER PRIMARY KEY AUTOINCREMENT,
    artwork_id INTEGER NOT NULL,
    rating INTEGER CHECK (rating BETWEEN 1 AND 10),
    review TEXT,
    state TEXT NOT NULL CHECK (state IN ('PENDING','WATCHING','DONE')),
    beginDate TEXT,
    endDate TEXT,
    FOREIGN KEY (artwork_id) REFERENCES artwork(artwork_id) ON DELETE CASCADE
);

---------------------------------------------------------------------
-- Tablas Intermedias
---------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS artwork_category (
  artwork_id INTEGER NOT NULL,
  category_id INTEGER NOT NULL,
  PRIMARY KEY (artwork_id, category_id),
  FOREIGN KEY (artwork_id) REFERENCES artwork(artwork_id) ON DELETE CASCADE,
  FOREIGN KEY (category_id) REFERENCES category(category_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS artwork_franchise (
  artwork_id INTEGER NOT NULL,
  franchise_id INTEGER NOT NULL,
  PRIMARY KEY (artwork_id, franchise_id),
  FOREIGN KEY (artwork_id) REFERENCES artwork(artwork_id) ON DELETE CASCADE,
  FOREIGN KEY (franchise_id) REFERENCES franchise(franchise_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS artwork_gamePlatform (
  artwork_id INTEGER NOT NULL,
  gamePlatform_id INTEGER NOT NULL,
  PRIMARY KEY (artwork_id, gamePlatform_id),
  FOREIGN KEY (artwork_id) REFERENCES artwork(artwork_id) ON DELETE CASCADE,
  FOREIGN KEY (gamePlatform_id) REFERENCES gamePlatform(gamePlatform_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS artwork_whereToSee (
  artwork_id INTEGER NOT NULL,
  whereToSee_id INTEGER NOT NULL,
  PRIMARY KEY (artwork_id, whereToSee_id),
  FOREIGN KEY (artwork_id) REFERENCES artwork(artwork_id) ON DELETE CASCADE,
  FOREIGN KEY (whereToSee_id) REFERENCES whereToSee(whereToSee_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS book_format (
  artwork_id INTEGER NOT NULL,
  format     TEXT NOT NULL CHECK (format IN ('PAPER','DIGITAL','AUDIOBOOK')),
  PRIMARY KEY (artwork_id, format),
  FOREIGN KEY (artwork_id) REFERENCES artwork(artwork_id) ON DELETE CASCADE
);
