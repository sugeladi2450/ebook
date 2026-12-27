import { Button, Tag, message } from "antd";
import { useState } from "react";
import { Link, Navigate, useLoaderData, useLocation, useNavigate } from "react-router-dom";
import BookReviews from "../../components/books/BookReviews";
import CheckoutModal from "../../components/checkout/CheckoutModal";
import usePageTitle from "../../hooks/usePageTitle";
import { getCurrentUser } from "../../services/auth/authService";
import { addCartItem } from "../../services/cart/cartApiService";
import { directCheckout } from "../../services/orders/orderApiService";
import { fetchAddresses } from "../../services/profile/addressApiService";

export default function BookDetailPage({ pageData, siteName }) {
  const { book: loadedBook } = useLoaderData();
  const location = useLocation();
  const navigate = useNavigate();
  const bookFromState = location.state?.book;
  const book = loadedBook || bookFromState;
  const [adding, setAdding] = useState(false);
  const [buying, setBuying] = useState(false);
  const [checkoutOpen, setCheckoutOpen] = useState(false);
  const [addresses, setAddresses] = useState([]);
  const [loadingAddresses, setLoadingAddresses] = useState(false);

  const pageTitle = book ? `${siteName} - ${book.title}` : `${siteName} - 书籍详情`;
  usePageTitle(pageTitle);

  if (!book) {
    return <Navigate replace to="/" />;
  }

  const stock = Number(book.stock ?? 0);
  const checkoutItems = [{ id: book.id, book, number: 1 }];

  async function handleAddToCart() {
    const user = getCurrentUser();

    if (!user) {
      message.warning("请先登录");
      navigate("/login");
      return;
    }
    if (stock <= 0) {
      message.warning("该书库存不足，暂不能加入购物车");
      return;
    }

    setAdding(true);
    try {
      await addCartItem(user.id, book.id, 1);
      message.success("已加入购物车");
      navigate("/cart");
    } catch (error) {
      message.error(error.message || "加入购物车失败");
    } finally {
      setAdding(false);
    }
  }

  async function handleBuyNow() {
    const user = getCurrentUser();

    if (!user) {
      message.warning("请先登录");
      navigate("/login");
      return;
    }
    if (stock <= 0) {
      message.warning("该书库存不足，暂不能购买");
      return;
    }

    setCheckoutOpen(true);
    setLoadingAddresses(true);
    try {
      const nextAddresses = await fetchAddresses(user.id);
      setAddresses(nextAddresses);
    } catch (error) {
      setAddresses([]);
      message.error(error.message || "收货地址加载失败");
    } finally {
      setLoadingAddresses(false);
    }
  }

  async function handleDirectCheckout(selectedAddressId) {
    const user = getCurrentUser();

    if (!user) {
      message.warning("请先登录");
      setCheckoutOpen(false);
      navigate("/login");
      return;
    }

    setBuying(true);
    try {
      await directCheckout(user.id, book.id, 1, selectedAddressId);
      message.success("下单成功");
      setCheckoutOpen(false);
      navigate("/orders");
    } catch (error) {
      message.error(error.message || "立即购买失败");
    } finally {
      setBuying(false);
    }
  }

  function handleManageAddresses() {
    setCheckoutOpen(false);
    navigate("/profile");
  }

  return (
    <article className="book-detail" aria-label="书籍详情">
      <div className="book-detail__layout">
        <section className="book-detail__cover-card site-card" aria-label="书籍封面">
          <img
            alt={`《${book.title}》封面`}
            className="book-detail__cover"
            loading="lazy"
            src={book.cover}
          />
          <p className="book-detail__cover-hint">{pageData.coverHint}</p>
          <Link className="book-detail__back" to="/">
            {pageData.backText}
          </Link>
        </section>

        <section className="book-detail__info site-card" aria-label="书籍信息">
          <header className="book-detail__header">
            <h1 className="book-detail__title">{book.title}</h1>

            <div className="book-detail__meta" aria-label="基础信息">
              <div className="book-detail__meta-row">
                <div className="book-detail__kv">
                  <span className="book-detail__k">作者</span>
                  <span className="book-detail__v">{book.author}</span>
                </div>

                <Tag className="book-detail__tag" aria-label="分类">
                  {book.tag}
                </Tag>
              </div>

              <div className="book-detail__meta-row">
                <div className="book-detail__kv">
                  <span className="book-detail__k">译者</span>
                  <span className="book-detail__v">{book.translator}</span>
                </div>

                <div className="book-detail__kv">
                  <span className="book-detail__k">ISBN</span>
                  <span className="book-detail__v">{book.isbn || "未填写"}</span>
                </div>
              </div>

              <div className="book-detail__meta-row">
                <div className="book-detail__kv">
                  <span className="book-detail__k">库存</span>
                  <span className="book-detail__v">{stock}</span>
                </div>

                <div className="book-detail__kv">
                  <span className="book-detail__k">出版社</span>
                  <span className="book-detail__v">{book.publishLine || "暂无出版信息"}</span>
                </div>
              </div>
            </div>

            <div className="book-detail__price" aria-label="价格">
              <span className="book-detail__price-label">{pageData.priceLabel}</span>
              <span className="book-detail__price-value">{book.priceText}</span>
            </div>

            <div className="book-detail__actions" aria-label="操作按钮">
              <Button
                className="book-detail__button book-detail__button--cart"
                disabled={stock <= 0}
                htmlType="button"
                loading={adding}
                onClick={handleAddToCart}
              >
                {pageData.addToCartText}
              </Button>
              <Button
                className="book-detail__button book-detail__button--buy"
                disabled={stock <= 0}
                htmlType="button"
                loading={buying}
                type="primary"
                onClick={handleBuyNow}
              >
                {pageData.buyNowText}
              </Button>
            </div>
          </header>

          <section className="book-detail__section" aria-label="书籍详情介绍">
            <h2 className="book-detail__section-title">{pageData.summaryTitle}</h2>
            <p className="book-detail__section-text">{book.intro}</p>
            <p className="book-detail__section-text">{book.intro2}</p>
          </section>
        </section>
      </div>

      <BookReviews bookId={book.id} key={book.id} />
      <CheckoutModal
        addresses={addresses}
        items={checkoutItems}
        loadingAddresses={loadingAddresses}
        open={checkoutOpen}
        submitting={buying}
        onCancel={() => setCheckoutOpen(false)}
        onManageAddresses={handleManageAddresses}
        onSubmit={handleDirectCheckout}
      />
    </article>
  );
}
