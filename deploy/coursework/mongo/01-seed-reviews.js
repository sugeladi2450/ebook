const reviews = db.getSiblingDB("ebook_reviews").reviews;

reviews.createIndex({ bookId: 1 });
const examples = [
  [1, 1, "林悦", 5, "叙事紧凑，读完很难忘。", [["周宁", "结尾尤其令人印象深刻。"], ["何雨", "我也推荐这本。"]]],
  [2, 1, "陈一", 4, "值得细读，部分章节节奏偏慢。", [["林悦", "中段适合分几次读。"]]],
  [3, 1, "陆文", 5, "主题有余韵，译文流畅。", [["陈一", "这一版注释也很好。"], ["周宁", "准备再读一遍。"], ["何雨", "已加入书单。"]]],
  [4, 1, "周宁", 3, "设定出色，人物刻画可以再深入。", [["陆文", "我更喜欢它的世界观。"]]],
  [5, 1, "何雨", 4, "适合和朋友一起讨论。", [["陆文", "讨论时可以对照结尾。"], ["陈一", "已经推荐给朋友了。"]]],
  [6, 2, "林悦", 2, "内容扎实，入门阅读有难度。", [["周宁", "可以先学基础语法。"]]],
];

reviews.bulkWrite(examples.map(([id, bookId, reviewer, rating, text, replies]) => ({
  updateOne: {
    filter: { _id: `assignment9-${id}` },
    update: { $set: { bookId, reviewer, rating, text, replies: replies.map(([reviewer, text]) => ({ reviewer, text })) } },
    upsert: true,
  },
})));
