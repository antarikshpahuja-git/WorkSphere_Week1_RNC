import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Users, FolderKanban, Layers, CheckCircle2, ArrowRight, Server } from 'lucide-react';
import StatCard from '../components/StatCard';
import Badge from '../components/Badge';
import ProgressBar from '../components/ProgressBar';
import ActivityFeed from '../components/ActivityFeed';
import {
  PROJECTS,
  USERS_DIRECTORY,
  TEAMS_SUMMARY,
  ADMIN_ACTIVITIES,
  KANBAN_TASKS,
  SYSTEM_INFO,
} from '../data/mockData';

const ROLE_FILTERS = ['ALL', 'ADMIN', 'MANAGER', 'EMPLOYEE'];

export default function AdminDashboard() {
  const [roleFilter, setRoleFilter] = useState('ALL');

  const filteredUsers = useMemo(() => {
    if (roleFilter === 'ALL') return USERS_DIRECTORY;
    return USERS_DIRECTORY.filter((u) => u.role === roleFilter);
  }, [roleFilter]);

  const doneCount = KANBAN_TASKS.filter((t) => t.status === 'DONE').length;
  const activeProjectsCount = PROJECTS.filter((p) => p.status !== 'COMPLETED').length;
  const atRiskCount = PROJECTS.filter((p) => p.status === 'AT_RISK').length;
  const overallCompletion = Math.round(
    PROJECTS.reduce((acc, p) => acc + p.progress, 0) / PROJECTS.length
  );

  return (
    <div className="space-y-6">
      {/* KPI Row */}
      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4" aria-label="Platform Statistics">
        <StatCard
          label="Total Users"
          value={USERS_DIRECTORY.length}
          hint="7 active · 1 inactive"
          hintTone="positive"
          icon={Users}
          tone="indigo"
        />
        <StatCard
          label="Active Projects"
          value={activeProjectsCount}
          hint={`${atRiskCount} project needs attention`}
          hintTone="danger"
          icon={FolderKanban}
          tone="violet"
        />
        <StatCard
          label="Active Teams"
          value={TEAMS_SUMMARY.length}
          hint="48 total assigned seats"
          icon={Layers}
          tone="sky"
        />
        <StatCard
          label="Avg. Completion"
          value={`${overallCompletion}%`}
          hint={`${doneCount}/${KANBAN_TASKS.length} sample tasks done`}
          hintTone="positive"
          icon={CheckCircle2}
          tone="emerald"
        />
      </section>

      {/* Main Grid */}
      <div className="grid grid-cols-1 gap-6 xl:grid-cols-3">
        {/* Left 2 Columns */}
        <div className="space-y-6 xl:col-span-2">
          {/* All Projects & Teams Overview */}
          <section
            id="all-projects"
            className="scroll-mt-20 rounded-xl border border-slate-200 bg-white shadow-xs"
          >
            <div className="flex flex-wrap items-center justify-between gap-2 border-b border-slate-100 px-5 py-4">
              <div>
                <h2 className="text-base font-semibold text-slate-900">
                  All Projects &amp; Teams Overview
                </h2>
                <p className="text-xs text-slate-500">
                  Cross-organization portfolio progress and ownership
                </p>
              </div>
              <Link
                to="/kanban"
                className="inline-flex items-center gap-1.5 text-xs font-semibold text-indigo-600 hover:text-indigo-700"
              >
                Open Kanban
                <ArrowRight className="h-3.5 w-3.5" aria-hidden="true" />
              </Link>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-4 py-3">Project</th>
                    <th className="px-4 py-3">Team</th>
                    <th className="hidden px-4 py-3 md:table-cell">Manager</th>
                    <th className="px-4 py-3">Progress</th>
                    <th className="px-4 py-3">Status</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {PROJECTS.map((project) => (
                    <tr key={project.id} className="hover:bg-slate-50/70">
                      <td className="px-4 py-3 font-medium text-slate-900">{project.name}</td>
                      <td className="px-4 py-3 text-slate-600">{project.team}</td>
                      <td className="hidden px-4 py-3 text-slate-600 md:table-cell">{project.manager}</td>
                      <td className="px-4 py-3">
                        <div className="flex w-24 items-center gap-2">
                          <ProgressBar
                            value={project.progress}
                            tone={
                              project.status === 'COMPLETED'
                                ? 'emerald'
                                : project.status === 'AT_RISK'
                                  ? 'rose'
                                  : 'indigo'
                            }
                            label={`${project.name} completion`}
                          />
                          <span className="w-8 text-right text-xs font-semibold text-slate-700">
                            {project.progress}%
                          </span>
                        </div>
                      </td>
                      <td className="px-4 py-3">
                        <Badge value={project.status} dot />
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>

          {/* User & Role Directory */}
          <section
            id="users-roles"
            className="scroll-mt-20 rounded-xl border border-slate-200 bg-white shadow-xs"
          >
            <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 px-5 py-4">
              <div>
                <h2 className="text-base font-semibold text-slate-900">User &amp; Role Directory</h2>
                <p className="text-xs text-slate-500">
                  Inspect organization members and assigned access roles
                </p>
              </div>
              <div className="flex flex-wrap gap-1.5" role="group" aria-label="Filter users by role">
                {ROLE_FILTERS.map((role) => (
                  <button
                    key={role}
                    type="button"
                    onClick={() => setRoleFilter(role)}
                    aria-pressed={roleFilter === role}
                    className={`rounded-lg px-2.5 py-1 text-xs font-medium transition-colors ${
                      roleFilter === role
                        ? 'bg-indigo-600 text-white'
                        : 'bg-slate-100 text-slate-600 hover:bg-slate-200'
                    }`}
                  >
                    {role === 'ALL'
                      ? 'All'
                      : role.charAt(0) + role.slice(1).toLowerCase()}
                  </button>
                ))}
              </div>
            </div>

            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                  <tr>
                    <th className="px-4 py-3">User</th>
                    <th className="hidden px-4 py-3 sm:table-cell">Team</th>
                    <th className="px-4 py-3">Role</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="hidden px-4 py-3 text-right 2xl:table-cell">Last Active</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {filteredUsers.map((person) => (
                    <tr key={person.id} className="hover:bg-slate-50/70">
                      <td className="px-4 py-3">
                        <div className="flex items-center gap-2.5">
                          <span
                            className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-xs font-bold ${person.avatarColor}`}
                          >
                            {person.initials}
                          </span>
                          <div className="min-w-0">
                            <p className="truncate font-medium text-slate-900">{person.name}</p>
                            <p className="truncate text-xs text-slate-500">{person.email}</p>
                          </div>
                        </div>
                      </td>
                      <td className="hidden px-4 py-3 text-slate-600 sm:table-cell">{person.team}</td>
                      <td className="px-4 py-3">
                        <Badge value={person.role} />
                      </td>
                      <td className="px-4 py-3">
                        <Badge value={person.status} dot />
                      </td>
                      <td className="hidden px-4 py-3 text-right text-xs text-slate-500 2xl:table-cell">
                        {person.lastActive}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </section>
        </div>

        {/* Right Sidebar Column */}
        <div className="space-y-6">
          <div id="activity-log" className="scroll-mt-20">
            <ActivityFeed title="Recent Platform Activity" items={ADMIN_ACTIVITIES} />
          </div>

          {/* System Information */}
          <section className="rounded-xl border border-slate-200 bg-white shadow-xs">
            <div className="flex items-center gap-2 border-b border-slate-100 px-5 py-4">
              <Server className="h-4 w-4 text-indigo-600" aria-hidden="true" />
              <h2 className="text-base font-semibold text-slate-900">System Information</h2>
            </div>
            <dl className="divide-y divide-slate-100 text-sm">
              {SYSTEM_INFO.map((entry) => (
                <div key={entry.label} className="flex items-center justify-between gap-3 px-5 py-3">
                  <dt className="text-slate-500">{entry.label}</dt>
                  <dd className="text-right font-medium text-slate-900">{entry.value}</dd>
                </div>
              ))}
            </dl>
          </section>

          {/* Teams Capacity Snapshot */}
          <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-xs">
            <h2 className="text-base font-semibold text-slate-900">Team Utilization</h2>
            <p className="mt-0.5 text-xs text-slate-500">Current allocation across teams</p>
            <div className="mt-4 space-y-3.5">
              {TEAMS_SUMMARY.slice(0, 4).map((team) => (
                <div key={team.id}>
                  <div className="mb-1 flex items-center justify-between text-xs">
                    <span className="font-medium text-slate-700">
                      {team.name}{' '}
                      <span className="text-slate-400">({team.members})</span>
                    </span>
                    <span className="font-semibold text-slate-900">{team.utilization}%</span>
                  </div>
                  <ProgressBar
                    value={team.utilization}
                    tone={team.utilization >= 90 ? 'amber' : 'indigo'}
                    label={`${team.name} utilization`}
                  />
                </div>
              ))}
            </div>
          </section>
        </div>
      </div>
    </div>
  );
}
