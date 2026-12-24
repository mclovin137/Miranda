import { Routes } from '@angular/router';

export const routes: Routes = [
  { path: '', title: 'Envios · Miranda', loadComponent: () => import('./busca').then((m) => m.Busca) },
  { path: 'envios/:id', title: 'Linha do tempo · Miranda', loadComponent: () => import('./detalhe').then((m) => m.DetalheDoEnvio) },
  { path: '**', redirectTo: '' },
];
