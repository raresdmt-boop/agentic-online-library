INSERT IGNORE INTO authors (full_name) VALUES
    ('Liviu Rebreanu'),
    ('Ioan Slavici'),
    ('Mihail Sadoveanu'),
    ('Camil Petrescu'),
    ('Ion Creanga'),
    ('Mircea Eliade');

INSERT IGNORE INTO books (isbn, title, published_year, total_copies, created_at) VALUES
    ('9789734690011', 'Ion', 1920, 3, NOW(6)),
    ('9789734690028', 'Padurea spanzuratilor', 1922, 2, NOW(6)),
    ('9789734690035', 'Mara', 1906, 2, NOW(6)),
    ('9789734690042', 'Moara cu noroc', 1881, 1, NOW(6)),
    ('9789734690059', 'Baltagul', 1930, 4, NOW(6)),
    ('9789734690066', 'Hanu Ancutei', 1928, 2, NOW(6)),
    ('9789734690073', 'Ultima noapte de dragoste, intaia noapte de razboi', 1930, 3, NOW(6)),
    ('9789734690080', 'Patul lui Procust', 1933, 2, NOW(6)),
    ('9789734690097', 'Amintiri din copilarie', 1892, 5, NOW(6)),
    ('9789734690103', 'Povestea lui Harap-Alb', 1877, 3, NOW(6)),
    ('9789734690110', 'Maitreyi', 1933, 2, NOW(6)),
    ('9789734690127', 'Noaptea de Sanziene', 1955, 1, NOW(6)),
    ('9789734690134', 'Antologia prozei romanesti', 1960, 3, NOW(6)),
    ('9789734690141', 'Nuvele si povestiri', 1970, 2, NOW(6)),
    ('9789734690158', 'Romanul interbelic', 1980, 2, NOW(6));

INSERT IGNORE INTO book_authors (book_id, author_id)
SELECT b.id, a.id
FROM (VALUES
    ROW('9789734690011', 'Liviu Rebreanu'),
    ROW('9789734690028', 'Liviu Rebreanu'),
    ROW('9789734690035', 'Ioan Slavici'),
    ROW('9789734690042', 'Ioan Slavici'),
    ROW('9789734690059', 'Mihail Sadoveanu'),
    ROW('9789734690066', 'Mihail Sadoveanu'),
    ROW('9789734690073', 'Camil Petrescu'),
    ROW('9789734690080', 'Camil Petrescu'),
    ROW('9789734690097', 'Ion Creanga'),
    ROW('9789734690103', 'Ion Creanga'),
    ROW('9789734690110', 'Mircea Eliade'),
    ROW('9789734690127', 'Mircea Eliade'),
    ROW('9789734690134', 'Liviu Rebreanu'),
    ROW('9789734690134', 'Mihail Sadoveanu'),
    ROW('9789734690141', 'Ioan Slavici'),
    ROW('9789734690141', 'Ion Creanga'),
    ROW('9789734690158', 'Camil Petrescu'),
    ROW('9789734690158', 'Mircea Eliade')
) AS seed (isbn, full_name)
JOIN books b ON b.isbn = seed.isbn
JOIN authors a ON a.full_name = seed.full_name;
