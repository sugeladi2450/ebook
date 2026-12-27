const reviews = db.getSiblingDB("ebook_reviews").reviews;
const bookId = Number(process.env.BOOK_ID ?? "1");
if (!Number.isSafeInteger(bookId) || bookId < 1) throw new Error("BOOK_ID must be a positive integer");

const pipeline = [
  { $match: { bookId } },
  // Average each review once, even when its replies array contains multiple entries.
  { $facet: {
    scores: [{ $group: { _id: "$bookId", averageRating: { $avg: "$rating" }, reviewCount: { $sum: 1 } } }],
    replies: [{ $unwind: "$replies" }, { $count: "totalReplies" }],
  } },
  { $project: {
    _id: 0,
    bookId: { $literal: bookId },
    averageRating: { $ifNull: [{ $arrayElemAt: ["$scores.averageRating", 0] }, null] },
    reviewCount: { $ifNull: [{ $arrayElemAt: ["$scores.reviewCount", 0] }, 0] },
    totalReplies: { $ifNull: [{ $arrayElemAt: ["$replies.totalReplies", 0] }, 0] },
  } },
];

printjson(reviews.aggregate(pipeline).toArray());
