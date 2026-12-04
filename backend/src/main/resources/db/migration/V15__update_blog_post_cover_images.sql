-- The V13 seed used generic collection thumbnails as blog covers (a placeholder).
-- Replace them with dedicated cover art matching each post's actual title/topic.
UPDATE blog_posts SET cover_image_url = '/blog/understanding-amethyst.jpg' WHERE slug = 'understanding-amethyst';
UPDATE blog_posts SET cover_image_url = '/blog/the-power-of-intention.jpg' WHERE slug = 'the-power-of-intention';
UPDATE blog_posts SET cover_image_url = '/blog/a-guide-to-rare-stones.jpg' WHERE slug = 'a-guide-to-rare-stones';
