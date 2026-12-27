CREATE CONSTRAINT user_username_unique IF NOT EXISTS
FOR (u:User) REQUIRE u.username IS UNIQUE;

CREATE CONSTRAINT book_book_id_unique IF NOT EXISTS
FOR (b:Book) REQUIRE b.bookId IS UNIQUE;

UNWIND ['coursework', 'graph-lin', 'graph-zhou', 'graph-he', 'graph-lu'] AS username
MERGE (:User {username: username});

// IDs and titles correspond to the coursework MySQL book catalog.
UNWIND [
  {id: 1, title: '1984'},
  {id: 2, title: 'C++ Primer 中文版（第 5 版）'},
  {id: 3, title: 'Java 核心技术·卷 I（原书第 12 版）'},
  {id: 4, title: 'Java 语言程序设计（基础篇 原书第 10 版）'},
  {id: 5, title: 'Go 专家编程'}
] AS row
MERGE (b:Book {bookId: row.id})
ON CREATE SET b.title = row.title;

// Store one edge per friendship. Recommendation traverses it in both directions.
UNWIND [
  ['coursework','graph-lin'], ['coursework','graph-zhou'],
  ['graph-lin','graph-he'], ['graph-zhou','graph-he'], ['graph-he','graph-lu']
] AS link
MATCH (left:User {username: link[0]}), (right:User {username: link[1]})
MERGE (left)-[:FRIEND_OF]->(right);

UNWIND [
  ['coursework',1], ['graph-lin',1], ['graph-lin',2], ['graph-lin',3],
  ['graph-zhou',2], ['graph-he',2], ['graph-he',4], ['graph-lu',5]
] AS purchase
MATCH (u:User {username: purchase[0]}), (b:Book {bookId: purchase[1]})
MERGE (u)-[:PURCHASED]->(b);
