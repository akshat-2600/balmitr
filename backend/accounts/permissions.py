from rest_framework.permissions import BasePermission, SAFE_METHODS

from .models import User


def scoped_centres(user, queryset):
    """Always scope before retrieving a centre or a record belonging to it."""
    if not user.is_authenticated or not user.is_active:
        return queryset.none()
    if user.is_superuser:
        return queryset
    if user.role not in (User.Role.ADMIN, User.Role.SUPERVISOR, User.Role.AWW):
        return queryset.none()
    return queryset.filter(assignments__user=user).distinct()


class IsCentreAdministrator(BasePermission):
    def has_permission(self, request, view):
        user = request.user
        return bool(user.is_authenticated and user.is_active and
                    (user.is_superuser or user.role == User.Role.ADMIN))


class CanAccessAssignedCentre(BasePermission):
    """Use with a pre-scoped queryset; AWW and supervisors have read access."""
    def has_permission(self, request, view):
        user = request.user
        if not user.is_authenticated or not user.is_active:
            return False
        if user.is_superuser or user.role == User.Role.ADMIN:
            return True
        return request.method in SAFE_METHODS and user.role in (User.Role.AWW, User.Role.SUPERVISOR)

    def has_object_permission(self, request, view, obj):
        from centres.models import Centre
        centre_id = obj.pk if isinstance(obj, Centre) else obj.centre_id
        return scoped_centres(request.user, Centre.objects.filter(pk=centre_id, deleted_at__isnull=True)).exists()
