-- =============================================================================
-- moviedb - Target database schema (MariaDB 11.4)
-- Data source: resources/IMDb_movies_limpio.csv
--
-- movie               main table
-- genre, actor,       catalogs (id + name only)
-- director
-- movie_genre,        N:M join tables
-- movie_actor,
-- movie_director
-- =============================================================================

DROP DATABASE IF EXISTS moviedb;
CREATE DATABASE moviedb
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_uca1400_ai_ci;

USE moviedb;

-- -----------------------------------------------------------------------------
-- Main table
-- -----------------------------------------------------------------------------
CREATE TABLE movie (
    movie_id         INT UNSIGNED      NOT NULL AUTO_INCREMENT,
    imdb_code        VARCHAR(10)       NOT NULL,   -- id from the CSV (tt0012494)
    title            VARCHAR(255)      NOT NULL,
    original_title   VARCHAR(255)      NOT NULL,
    release_year     SMALLINT UNSIGNED NOT NULL,   -- 1921 .. 2019
    duration         SMALLINT UNSIGNED NOT NULL,   -- minutes (max. 3360)
    country          VARCHAR(255)      NULL,       -- free text, e.g. "USA, France"
    language         VARCHAR(255)      NULL,       -- free text, e.g. "English, Spanish"
    description      VARCHAR(500)      NULL,
    avg_vote         DECIMAL(3,1)      NOT NULL,   -- 1.0 .. 10.0
    votes            INT UNSIGNED      NOT NULL,
    budget           DECIMAL(15,2)     NOT NULL,   -- US dollars
    CONSTRAINT pk_movie PRIMARY KEY (movie_id),
    CONSTRAINT uq_movie_imdb_code UNIQUE (imdb_code),
    CONSTRAINT ck_movie_avg_vote CHECK (avg_vote BETWEEN 0 AND 10)
) ENGINE = InnoDB;

-- -----------------------------------------------------------------------------
-- Catalog tables
-- -----------------------------------------------------------------------------
CREATE TABLE genre (
    genre_id   SMALLINT UNSIGNED NOT NULL AUTO_INCREMENT,
    name       VARCHAR(50)       NOT NULL,
    CONSTRAINT pk_genre PRIMARY KEY (genre_id),
    CONSTRAINT uq_genre_name UNIQUE (name)
) ENGINE = InnoDB;

CREATE TABLE actor (
    actor_id   INT UNSIGNED NOT NULL AUTO_INCREMENT,
    name       VARCHAR(100) NOT NULL,
    CONSTRAINT pk_actor PRIMARY KEY (actor_id),
    CONSTRAINT uq_actor_name UNIQUE (name)
) ENGINE = InnoDB;

CREATE TABLE director (
    director_id  INT UNSIGNED NOT NULL AUTO_INCREMENT,
    name         VARCHAR(100) NOT NULL,
    CONSTRAINT pk_director PRIMARY KEY (director_id),
    CONSTRAINT uq_director_name UNIQUE (name)
) ENGINE = InnoDB;

-- -----------------------------------------------------------------------------
-- N:M join tables (composite primary key made of the two foreign keys)
-- -----------------------------------------------------------------------------
CREATE TABLE movie_genre (
    movie_id     INT UNSIGNED      NOT NULL,
    genre_id     SMALLINT UNSIGNED NOT NULL,
    CONSTRAINT pk_movie_genre PRIMARY KEY (movie_id, genre_id),
    CONSTRAINT fk_movie_genre_movie FOREIGN KEY (movie_id)
        REFERENCES movie (movie_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_movie_genre_genre FOREIGN KEY (genre_id)
        REFERENCES genre (genre_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB;

CREATE TABLE movie_actor (
    movie_id     INT UNSIGNED NOT NULL,
    actor_id     INT UNSIGNED NOT NULL,
    CONSTRAINT pk_movie_actor PRIMARY KEY (movie_id, actor_id),
    CONSTRAINT fk_movie_actor_movie FOREIGN KEY (movie_id)
        REFERENCES movie (movie_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_movie_actor_actor FOREIGN KEY (actor_id)
        REFERENCES actor (actor_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB;

CREATE TABLE movie_director (
    movie_id     INT UNSIGNED NOT NULL,
    director_id  INT UNSIGNED NOT NULL,
    CONSTRAINT pk_movie_director PRIMARY KEY (movie_id, director_id),
    CONSTRAINT fk_movie_director_movie FOREIGN KEY (movie_id)
        REFERENCES movie (movie_id) ON DELETE CASCADE ON UPDATE CASCADE,
    CONSTRAINT fk_movie_director_director FOREIGN KEY (director_id)
        REFERENCES director (director_id) ON DELETE RESTRICT ON UPDATE CASCADE
) ENGINE = InnoDB;
