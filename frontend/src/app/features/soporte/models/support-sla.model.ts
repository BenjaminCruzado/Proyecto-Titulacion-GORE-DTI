export interface SupportSlaConfiguration {
  horasMaximasAsignacion: number;
  porcentajeAlertaPreventiva: number;
  horasMaximasResolucion: Record<'Baja'|'Media'|'Alta'|'Critica',number>;
  fechaActualizacion: string;
}
export interface SupportSlaConfigurationUpdate {
  horasMaximasAsignacion:number;porcentajeAlertaPreventiva:number;
  horasResolucionBaja:number;horasResolucionMedia:number;horasResolucionAlta:number;horasResolucionCritica:number;
}
export interface SupportSlaAudit {id:number;funcionarioId:number;funcionario:string;anterior:SupportSlaConfiguration;nueva:SupportSlaConfiguration;fechaRegistro:string;}
export type SupportAlertType='NUEVO_INGRESO'|'ASIGNACION_PREVENTIVA'|'ASIGNACION_VENCIDA'|'SLA_PREVENTIVO'|'SLA_INCUMPLIDO';
export const SUPPORT_ALERT_LABELS:Record<SupportAlertType,string>={
  NUEVO_INGRESO:'Ticket nuevo pendiente de asignación',
  ASIGNACION_VENCIDA:'Plazo de asignación incumplido',
  ASIGNACION_PREVENTIVA:'SLA de asignación preventivo',
  SLA_PREVENTIVO:'SLA de resolución preventivo',
  SLA_INCUMPLIDO:'SLA de resolución incumplido',
};
export function supportAlertLabel(type:string):string{return SUPPORT_ALERT_LABELS[type as SupportAlertType]??'Alerta de soporte';}
export interface SupportAlert {
  ticketId:number;codigoTicket:string;asunto:string;estado:string;prioridad:string|null;tipo:SupportAlertType;
  titulo:string;inicioReloj:string;horasTranscurridas:number;horasObjetivo:number;porcentajeUmbral:number|null;
}
export interface SupportAlertSummary {ticketsConAlertas:number;alertas:SupportAlert[];}
