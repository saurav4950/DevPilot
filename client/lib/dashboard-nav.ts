import { FolderGit2, LayoutDashboard, type LucideIcon } from "lucide-react";

export type DashboardNavItem = {
  title: string;
  href: string;
  icon: LucideIcon;
  exact?: boolean;
};

export type DashboardNavGroup = {
  label: string;
  items: DashboardNavItem[];
};

export const dashboardNavGroups: DashboardNavGroup[] = [
  {
    label: "Workspace",
    items: [
      { title: "Overview", href: "/dashboard", icon: LayoutDashboard, exact: true },
      { title: "Repositories", href: "/dashboard/repos", icon: FolderGit2 },
    ],
  },
];

export function isDashboardNavActive(
  pathname: string,
  href: string,
  exact = false
) {
  return exact ? pathname === href : pathname === href || pathname.startsWith(`${href}/`);
}
