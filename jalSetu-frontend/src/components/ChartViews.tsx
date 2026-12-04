import { Area, AreaChart, Bar, BarChart, CartesianGrid, Cell, Line, LineChart, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'

const axisTick = { fill: '#33473d', fontSize: 13, fontWeight: 600 }

export function ActivityChart({ data }: { data: any[] }) {
  return <ResponsiveContainer width="100%" height="100%"><AreaChart data={data} margin={{ top: 8, right: 4, left: -18, bottom: 0 }}>
    <defs><linearGradient id="reportsFill" x1="0" y1="0" x2="0" y2="1"><stop offset="0%" stopColor="#16866d" stopOpacity={0.18} /><stop offset="100%" stopColor="#16866d" stopOpacity={0} /></linearGradient></defs>
    <CartesianGrid vertical={false} stroke="#edf1ee" /><XAxis dataKey="d" axisLine={false} tickLine={false} tick={axisTick} dy={10} /><YAxis axisLine={false} tickLine={false} tick={axisTick} />
    <Tooltip contentStyle={{ border: '1px solid #dce5df', borderRadius: 12, fontSize: 13 }} /><Area type="monotone" dataKey="reports" stroke="#16866d" strokeWidth={2.5} fill="url(#reportsFill)" /><Area type="monotone" dataKey="inspections" stroke="#95c9b9" strokeWidth={2} fill="transparent" />
  </AreaChart></ResponsiveContainer>
}

export function CategoryChart({ data }: { data: { name: string; value: number; color: string }[] }) {
  return <ResponsiveContainer width="100%" height="100%"><PieChart><Pie data={data} dataKey="value" innerRadius={57} outerRadius={78} paddingAngle={4} stroke="none">{data.map((c) => <Cell key={c.name} fill={c.color} />)}</Pie><Tooltip /></PieChart></ResponsiveContainer>
}

export function WaterQualityChart({ data }: { data: any[] }) {
  return <ResponsiveContainer width="100%" height="100%"><LineChart data={data}><CartesianGrid vertical={false} stroke="#edf1ee" /><XAxis dataKey="d" axisLine={false} tickLine={false} tick={axisTick} /><YAxis axisLine={false} tickLine={false} tick={axisTick} /><Tooltip /><Line type="monotone" dataKey="ph" stroke="#16866d" strokeWidth={2.5} /><Line type="monotone" dataKey="oxygen" stroke="#70b8a2" strokeWidth={2.5} /></LineChart></ResponsiveContainer>
}

export function AnalyticsChart({ data }: { data: any[] }) {
  return <ResponsiveContainer width="100%" height="100%"><BarChart data={data}><CartesianGrid vertical={false} stroke="#edf1ee" /><XAxis dataKey="d" axisLine={false} tickLine={false} tick={axisTick} /><YAxis axisLine={false} tickLine={false} tick={axisTick} /><Tooltip /><Bar dataKey="inspections" fill="#16866d" radius={[5, 5, 0, 0]} /><Bar dataKey="reports" fill="#b9ddd1" radius={[5, 5, 0, 0]} /></BarChart></ResponsiveContainer>
}
