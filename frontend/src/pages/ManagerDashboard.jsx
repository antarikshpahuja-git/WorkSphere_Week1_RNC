import { Link } from 'react-router-dom';
import { FolderKanban, CheckSquare, AlertTriangle, TrendingUp, ArrowRight } from 'lucide-react';
import StatCard from '../components/StatCard';
import ProjectCard from '../components/ProjectCard';
import ActivityFeed from '../components/ActivityFeed';
import Badge from '../components/Badge';
import { useAuth } from '../context/AuthContext';
import { PROJECTS, TEAM_PERFORMANCE, MANAGER_ACTIVITIES } from '../data/mockData';

export default function ManagerDashboard() {
  const { user } = useAuth();
  const managedProjects = PROJECTS.filter((p) => p.manager === 'Priya Sharma');
  const openTasks = managedProjects.reduce((sum, p) => sum + p.openTasks, 0);
  const atRiskCount = managedProjects.filter((p) => p.status === 'AT_RISK').length;
  const avgOnTime = Math.round(
    TEAM_PERFORMANCE.reduce((sum, m) => sum + m.onTimeRate, 0) / TEAM_PERFORMANCE.length
  );

  return (
    <div className="space-y-6">
      {/* Greeting Header */}
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-xl border border-slate-200 bg-white px-5 py-4 shadow-xs">
        <div>
          <h2 className="text-lg font-semibold text-slate-900">
            Good morning, {user?.name?.split(' ')[0] || 'Manager'}
          </h2>
          <p className="mt-0.5 text-sm text-slate-500">
            Here is the live snapshot of your {managedProjects.length} managed projects and team
            capacity.
          </p>
        </div>
        <Link
          to="/kanban"
          className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-semibold text-white shadow-xs transition-colors hover:bg-indigo-700"
        >
          <span>View Kanban Board</span>
          <ArrowRight className="h-4 w-4" aria-hidden="true" />
        </Link>
      </div>

      {/* KPI Row */}
      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 xl:grid-cols-4" aria-label="Manager Statistics">
        <StatCard
          label="Managed Projects"
          value={managedProjects.length}
          hint={`${atRiskCount} marked at risk`}
          hintTone={atRiskCount > 0 ? 'danger' : 'positive'}
          icon={FolderKanban}
          tone="indigo"
        />
        <StatCard
          label="Open Tasks"
          value={openTasks}
          hint="Across active sprints"
          icon={CheckSquare}
          tone="amber"
        />
        <StatCard
          label="At-Risk Projects"
          value={atRiskCount}
          hint="Needs schedule review"
          hintTone={atRiskCount > 0 ? 'warning' : 'positive'}
          icon={AlertTriangle}
          tone="rose"
        />
        <StatCard
          label="Team On-Time Rate"
          value={`${avgOnTime}%`}
          hint="Strong delivery pace"
          hintTone="positive"
          icon={TrendingUp}
          tone="emerald"
        />
      </section>

      {/* Active Projects Grid */}
      <section id="active-projects" className="scroll-mt-20 space-y-4">
        <div className="flex items-center justify-between">
          <div>
            <h2 className="text-base font-semibold text-slate-900">Active Projects</h2>
            <p className="text-xs text-slate-500">Progress, staffing &amp; target deadlines</p>
          </div>
          <Link
            to="/kanban"
            className="text-xs font-semibold text-indigo-600 hover:text-indigo-700"
          >
            Inspect Tasks →
          </Link>
        </div>

        <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
          {managedProjects.map((project) => (
            <ProjectCard key={project.id} project={project} />
          ))}
        </div>
      </section>

      {/* Bottom Split: Team Performance + Updates */}
      <div className="grid grid-cols-1 gap-6 xl:grid-cols-3">
        <section
          id="team-performance"
          className="scroll-mt-20 rounded-xl border border-slate-200 bg-white shadow-xs xl:col-span-2"
        >
          <div className="border-b border-slate-100 px-5 py-4">
            <h2 className="text-base font-semibold text-slate-900">
              Team Performance &amp; Workload
            </h2>
            <p className="text-xs text-slate-500">
              Current task distribution and on-time completion rate per member
            </p>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full min-w-[580px] text-left text-sm">
              <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wider text-slate-500">
                <tr>
                  <th className="px-5 py-3">Member</th>
                  <th className="px-5 py-3 text-center">Done</th>
                  <th className="px-5 py-3 text-center">In Progress</th>
                  <th className="px-5 py-3 text-center">To Do</th>
                  <th className="px-5 py-3 text-center">On-Time</th>
                  <th className="px-5 py-3 text-right">Workload</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {TEAM_PERFORMANCE.map((member) => (
                  <tr key={member.id} className="hover:bg-slate-50/70">
                    <td className="px-5 py-3.5">
                      <div className="flex items-center gap-3">
                        <span
                          className={`flex h-8 w-8 shrink-0 items-center justify-center rounded-full text-xs font-bold ${member.avatarColor}`}
                        >
                          {member.initials}
                        </span>
                        <div>
                          <p className="font-medium text-slate-900">{member.name}</p>
                          <p className="text-xs text-slate-500">{member.role}</p>
                        </div>
                      </div>
                    </td>
                    <td className="px-5 py-3.5 text-center font-semibold text-emerald-700">
                      {member.completed}
                    </td>
                    <td className="px-5 py-3.5 text-center font-medium text-amber-700">
                      {member.inProgress}
                    </td>
                    <td className="px-5 py-3.5 text-center text-slate-600">{member.todo}</td>
                    <td className="px-5 py-3.5 text-center font-semibold text-slate-900">
                      {member.onTimeRate}%
                    </td>
                    <td className="px-5 py-3.5 text-right">
                      <Badge value={member.workload} dot />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>

        <ActivityFeed title="Recent Team Updates" items={MANAGER_ACTIVITIES} />
      </div>
    </div>
  );
}
