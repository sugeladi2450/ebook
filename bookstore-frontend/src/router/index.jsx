import { Navigate, Route, createBrowserRouter, createRoutesFromElements } from "react-router-dom";
import AppLayout from "../components/layout/AppLayout";
import AdminBooksPage from "../pages/admin/AdminBooksPage";
import AdminStatisticsPage from "../pages/admin/AdminStatisticsPage";
import AdminUsersPage from "../pages/admin/AdminUsersPage";
import AssistantPage from "../pages/assistant/AssistantPage";
import ShoppingAgentPage from "../pages/agent/ShoppingAgentPage";
import LoginPage from "../pages/auth/LoginPage";
import RegisterPage from "../pages/auth/RegisterPage";
import BookListPage from "../pages/books/BookListPage";
import CartPage from "../pages/cart/CartPage";
import OrdersPage from "../pages/orders/OrdersPage";
import ProfilePage from "../pages/profile/ProfilePage";
import UserStatisticsPage from "../pages/statistics/UserStatisticsPage";
import BookDetailPage from "../pages/books/BookDetailPage";
import { createBookDetailLoader, createBookListLoader } from "./loaders/bookListLoader";
import {
  createAdminLoader,
  createAdminOrdersLoader,
  createAdminStatisticsLoader,
  createCartLoader,
  createOrdersLoader,
  createProfileLoader,
  createUserStatisticsLoader,
} from "./loaders/accountLoaders";

export function createAppRouter(appData) {
  return createBrowserRouter(
    createRoutesFromElements(
      <Route element={<AppLayout navigation={appData.navigation} site={appData.site} />}>
        <Route
          index
          loader={createBookListLoader()}
          element={
            <BookListPage
              banners={appData.banners}
              pageData={appData.homePage}
              siteName={appData.site.name}
            />
          }
        />
        <Route
          path="/books/:bookId"
          loader={createBookDetailLoader()}
          element={
            <BookDetailPage
              pageData={appData.detailPage}
              siteName={appData.site.name}
            />
          }
        />
        <Route
          path="/cart"
          loader={createCartLoader()}
          element={
            <CartPage
              pageData={appData.cartPage}
              siteName={appData.site.name}
            />
          }
        />
        <Route
          path="/orders"
          loader={createOrdersLoader()}
          element={
            <OrdersPage
              pageData={appData.ordersPage}
              siteName={appData.site.name}
            />
          }
        />
        <Route
          path="/statistics"
          loader={createUserStatisticsLoader()}
          element={<UserStatisticsPage siteName={appData.site.name} />}
        />
        <Route
          path="/assistant"
          element={<AssistantPage siteName={appData.site.name} />}
        />
        <Route
          path="/shopping-agent"
          element={<ShoppingAgentPage siteName={appData.site.name} />}
        />
        <Route
          path="/profile"
          loader={createProfileLoader()}
          element={<ProfilePage pageData={appData.profilePage} siteName={appData.site.name} />}
        />
        <Route
          path="/admin/users"
          loader={createAdminLoader()}
          element={<AdminUsersPage siteName={appData.site.name} />}
        />
        <Route
          path="/admin/books"
          loader={createAdminLoader()}
          element={<AdminBooksPage siteName={appData.site.name} />}
        />
        <Route
          path="/admin/orders"
          loader={createAdminOrdersLoader()}
          element={
            <OrdersPage
              admin
              pageData={appData.ordersPage}
              siteName={appData.site.name}
            />
          }
        />
        <Route
          path="/admin/statistics"
          loader={createAdminStatisticsLoader()}
          element={<AdminStatisticsPage siteName={appData.site.name} />}
        />
        <Route
          path="/login"
          element={<LoginPage pageData={appData.loginPage} siteName={appData.site.name} />}
        />
        <Route
          path="/register"
          element={<RegisterPage pageData={appData.registerPage} siteName={appData.site.name} />}
        />
        <Route path="*" element={<Navigate replace to="/" />} />
      </Route>,
    ),
  );
}
