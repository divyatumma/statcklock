-- V2 seeds known development credentials. Keep those accounts disabled unless
-- the application explicitly runs with the development profile.
DO $$
BEGIN
    IF '${seed_enabled}' <> 'true' THEN
        UPDATE users
        SET enabled = FALSE
        WHERE (username = 'admin'
               AND email = 'admin@stocklock.dev'
               AND password_hash = '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy')
           OR (username = 'testuser'
               AND email = 'user@stocklock.dev'
               AND password_hash = '$2a$10$8KzPH.xtsBcKxrFXNjQJ0eO7SLEj5PJD2.KL0qXaI0sN9.0LVS.S6');
    END IF;
END
$$;
