from django.contrib import admin
from django.urls import include, path
from drf_spectacular.views import SpectacularAPIView, SpectacularSwaggerView
from rest_framework.routers import DefaultRouter

from accounts.views import LoginView, LogoutView, RefreshView
from centres.views import AssignmentViewSet, CentreViewSet

router = DefaultRouter()
router.register("centres", CentreViewSet, basename="centre")
router.register("centre-assignments", AssignmentViewSet, basename="centre-assignment")

urlpatterns = [
    path("admin/", admin.site.urls),
    path("api/schema/", SpectacularAPIView.as_view(), name="schema"),
    path("api/docs/", SpectacularSwaggerView.as_view(url_name="schema"), name="swagger-ui"),
    path("api/v1/auth/login/", LoginView.as_view(), name="login"),
    path("api/v1/auth/refresh/", RefreshView.as_view(), name="refresh"),
    path("api/v1/auth/logout/", LogoutView.as_view(), name="logout"),
]
urlpatterns += [path("api/v1/", include(router.urls))]
