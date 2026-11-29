-- Unidades do sistema. Os nomes são pt-PT; o cliente traduz pelo código.
-- Colheres e chávena são medidas de cozinha.

INSERT INTO unit (code, name, name_plural, abbreviation, dimension, to_base, is_base, is_system, sort_order) VALUES
    ('g',     'grama',          'gramas',           'g',       'mass',   1,    true,  true, 10),
    ('kg',    'quilograma',     'quilogramas',      'kg',      'mass',   1000, false, true, 11),
    ('ml',    'mililitro',      'mililitros',       'ml',      'volume', 1,    true,  true, 20),
    ('cl',    'centilitro',     'centilitros',      'cl',      'volume', 10,   false, true, 21),
    ('dl',    'decilitro',      'decilitros',       'dl',      'volume', 100,  false, true, 22),
    ('l',     'litro',          'litros',           'l',       'volume', 1000, false, true, 23),
    ('tsp',   'colher de chá',  'colheres de chá',  'c. chá',  'volume', 5,    false, true, 24),
    ('tbsp',  'colher de sopa', 'colheres de sopa', 'c. sopa', 'volume', 15,   false, true, 25),
    ('cup',   'chávena',        'chávenas',         'chávena', 'volume', 250,  false, true, 26),
    ('pc',    'unidade',        'unidades',         'un',      'count',  1,    true,  true, 30),
    ('dozen', 'dúzia',          'dúzias',           'dz',      'count',  12,   false, true, 31);
