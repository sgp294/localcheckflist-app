-------------------------------------------------------------------
-- Tables WITHOUT dependencies
-------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS artwork (
  artwork_id INTEGER PRIMARY KEY AUTOINCREMENT,
  type TEXT NOT NULL CHECK (type IN ('FILM','SERIE','VIDEOGAME','BOOK')),
  title TEXT NOT NULL,
  image TEXT,
  duration REAL,          -- Film, Serie, Videogame
  num_season INTEGER,     -- Serie only
  num_episode INTEGER,    -- Serie only
  pages INTEGER,          -- Book only
  chapters INTEGER,       -- Book only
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
-- Tables WITH dependencies
---------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS Review (
    review_id INTEGER PRIMARY KEY AUTOINCREMENT,
    artwork_id INTEGER NOT NULL,
    rating INTEGER CHECK (rating BETWEEN 1 AND 10),
    review TEXT,
    state TEXT NOT NULL CHECK (state IN ('PENDING','WATCHING','DONE')),
    beginDate TEXT,
    endDate TEXT,
    part_label TEXT,
    FOREIGN KEY (artwork_id) REFERENCES artwork(artwork_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_review_artwork_id ON Review(artwork_id);
CREATE INDEX IF NOT EXISTS idx_review_state ON Review(state);
CREATE INDEX IF NOT EXISTS idx_artwork_type ON artwork(type);

---------------------------------------------------------------------
-- Join tables
---------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS artwork_category (
  artwork_id INTEGER NOT NULL,
  category_id INTEGER NOT NULL,
  PRIMARY KEY (artwork_id, category_id),
  FOREIGN KEY (artwork_id) REFERENCES artwork(artwork_id) ON DELETE CASCADE,
  FOREIGN KEY (category_id) REFERENCES category(category_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_artwork_category_cat ON artwork_category(category_id);

CREATE TABLE IF NOT EXISTS artwork_franchise (
  artwork_id INTEGER NOT NULL,
  franchise_id INTEGER NOT NULL,
  PRIMARY KEY (artwork_id, franchise_id),
  FOREIGN KEY (artwork_id) REFERENCES artwork(artwork_id) ON DELETE CASCADE,
  FOREIGN KEY (franchise_id) REFERENCES franchise(franchise_id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_artwork_franchise_fran ON artwork_franchise(franchise_id);

CREATE TABLE IF NOT EXISTS review_gamePlatform (
  review_id INTEGER PRIMARY KEY,
  gamePlatform_id INTEGER NOT NULL,
  FOREIGN KEY (review_id) REFERENCES Review(review_id) ON DELETE CASCADE,
  FOREIGN KEY (gamePlatform_id) REFERENCES gamePlatform(gamePlatform_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS review_whereToSee (
  review_id INTEGER PRIMARY KEY,
  whereToSee_id INTEGER NOT NULL,
  FOREIGN KEY (review_id) REFERENCES Review(review_id) ON DELETE CASCADE,
  FOREIGN KEY (whereToSee_id) REFERENCES whereToSee(whereToSee_id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS review_book_format (
  review_id INTEGER PRIMARY KEY,
  format TEXT NOT NULL CHECK (format IN ('PAPER','DIGITAL','AUDIOBOOK')),
  FOREIGN KEY (review_id) REFERENCES Review(review_id) ON DELETE CASCADE
);
