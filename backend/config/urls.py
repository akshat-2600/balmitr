from django.contrib import admin
from django.urls import include, path
from drf_spectacular.views import SpectacularAPIView, SpectacularSwaggerView
from rest_framework.routers import DefaultRouter

from accounts.views import CurrentUserView, FirebaseExchangeView, LoginView, LogoutView, RefreshView
from accounts.devices import DeviceView
from centres.views import AssignmentViewSet, CentreViewSet
from children.views import ChildViewSet
from children.analytics_views import AnalyticsView, ExportView, ReportRequestView, ReportStatusView, DownloadView
from children.caregiver_views import FamilyView, GuidanceView, LinkView, RedeemView
from children.care_views import InterventionViewSet, ReferralViewSet, TaskViewSet, VisitViewSet
from children.measurement_views import AssessmentHistoryView, GrowthHistoryView, GrowthTrendView, MeasurementDetailView, MeasurementListView
from children.growth_views import ReferenceCurvesView
from children.recommendation_views import RecommendationFeedbackView, RecommendationView
from foods.views import FoodCatalogueView
from children.risk_views import ChildRiskView, CentreRiskView
from children.sync_views import SyncPullView, SyncPushView

router = DefaultRouter()
router.register("centres", CentreViewSet, basename="centre")
router.register("centre-assignments", AssignmentViewSet, basename="centre-assignment")
router.register("children", ChildViewSet, basename="child")
router.register("follow-up-tasks", TaskViewSet, basename="follow-up-task")
router.register("home-visits", VisitViewSet, basename="home-visit")
router.register("interventions", InterventionViewSet, basename="intervention")
router.register("referrals", ReferralViewSet, basename="referral")

urlpatterns = [
    path("api/v1/analytics/centres/", AnalyticsView.as_view(), name="analytics-centres"),
    path("api/v1/analytics/export/", ExportView.as_view(), name="analytics-export"),
    path("api/v1/reports/", ReportRequestView.as_view(), name="report-request"),
    path("api/v1/reports/<uuid:pk>/", ReportStatusView.as_view(), name="report-status"),
    path("api/v1/reports/<uuid:pk>/download/", DownloadView.as_view(), name="report-download"),
    path("api/v1/children/<uuid:child_id>/caregiver-link/", LinkView.as_view(), name="caregiver-link"),
    path("api/v1/caregiver/redeem/", RedeemView.as_view(), name="caregiver-redeem"),
    path("api/v1/caregiver/children/", FamilyView.as_view(), name="family-summary"),
    path("api/v1/caregiver/guidance/", GuidanceView.as_view(), name="family-guidance"),
    path("api/v1/sync/push/", SyncPushView.as_view(), name="sync-push"),
    path("api/v1/sync/pull/", SyncPullView.as_view(), name="sync-pull"),
    path("api/v1/devices/<uuid:installation_id>/", DeviceView.as_view(), name="push-device"),
    path("api/v1/children/<uuid:child_id>/risk/", ChildRiskView.as_view(), name="child-risk"),
    path("api/v1/centres/<uuid:centre_id>/risk/", CentreRiskView.as_view(), name="centre-risk"),
    path("admin/", admin.site.urls),
    path("api/schema/", SpectacularAPIView.as_view(), name="schema"),
    path("api/docs/", SpectacularSwaggerView.as_view(url_name="schema"), name="swagger-ui"),
    path("api/v1/auth/login/", LoginView.as_view(), name="login"),
    path("api/v1/auth/refresh/", RefreshView.as_view(), name="refresh"),
    path("api/v1/auth/logout/", LogoutView.as_view(), name="logout"),
    path("api/v1/auth/firebase/", FirebaseExchangeView.as_view(), name="firebase-exchange"),
    path("api/v1/users/me/", CurrentUserView.as_view(), name="current-user"),
    path("api/v1/growth/reference-curves/", ReferenceCurvesView.as_view(), name="growth-reference-curves"),
    path("api/v1/foods/catalogue/", FoodCatalogueView.as_view(), name="food-catalogue"),
    path("api/v1/children/<uuid:child_id>/measurements/", MeasurementListView.as_view(), name="measurement-list"),
    path("api/v1/children/<uuid:child_id>/measurements/<uuid:measurement_id>/", MeasurementDetailView.as_view(), name="measurement-detail"),
    path("api/v1/children/<uuid:child_id>/growth-history/", GrowthHistoryView.as_view(), name="growth-history"),
    path("api/v1/children/<uuid:child_id>/assessment-history/", AssessmentHistoryView.as_view(), name="assessment-history"),
    path("api/v1/children/<uuid:child_id>/growth-trend/", GrowthTrendView.as_view(), name="growth-trend"),
    path("api/v1/children/<uuid:child_id>/recommendations/", RecommendationView.as_view(), name="child-recommendations"),
    path("api/v1/children/<uuid:child_id>/recommendations/feedback/",
         RecommendationFeedbackView.as_view(), name="child-recommendation-feedback"),
]
urlpatterns += [path("api/v1/", include(router.urls))]
